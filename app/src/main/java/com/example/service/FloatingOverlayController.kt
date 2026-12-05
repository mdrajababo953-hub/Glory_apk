package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.python.AnsiParser
import com.example.python.IntegrityGuard
import com.example.python.PythonRuntimeManager
import com.example.python.RunnerStatus
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FloatingOverlayController(private val context: Context) {

  private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
  private val mainHandler = Handler(Looper.getMainLooper())
  private val tapThreshold = maxOf(ViewConfiguration.get(context).scaledTouchSlop, dp(12))

  private var scope: CoroutineScope? = null
  private var stateJob: Job? = null

  private var rootContainer: FrameLayout? = null
  private var bubbleView: A9XFloatingBubbleView? = null

  private var terminalPanel: LinearLayout? = null
  private var panelHeaderBar: LinearLayout? = null
  private var headerDivider: View? = null
  private var inputDivider: View? = null
  private var panelLed: View? = null
  private var panelTitle: TextView? = null
  private var onOffButton: TextView? = null
  private var terminalScroll: ScrollView? = null
  private var terminalText: TextView? = null
  private var updateBanner: LinearLayout? = null
  private var updateLinkText: TextView? = null
  private var updateJoinButton: TextView? = null
  private var inputRowBar: LinearLayout? = null
  private var inputPromptView: TextView? = null
  private var commandInput: EditText? = null
  private var sendCommandButton: TextView? = null
  private var currentUpdateUrl: String? = null

  private var layoutParams: WindowManager.LayoutParams? = null
  private var slideAnimator: ValueAnimator? = null
  private var isExpanded = false
  private var isShowing = false
  private var isTuckedOnEdge = false
  private var bubbleX = dp(8)
  private var bubbleY = dp(160)
  private var panelX = dp(16)
  private var panelY = dp(110)

  private val dimBubbleRunnable = Runnable {
    if (!isExpanded && isShowing) {
      dockAndDimBubbleOnEdge()
    }
  }

  private fun currentScreenSize(): Pair<Int, Int> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = windowManager.currentWindowMetrics.bounds
      Pair(bounds.width(), bounds.height())
    } else {
      val dm = context.resources.displayMetrics
      Pair(dm.widthPixels, dm.heightPixels)
    }
  }

  fun isOverlayShowing(): Boolean = isShowing

  fun show() {
    if (!IntegrityGuard.verifyOrExit(context)) return
    if (isShowing) {
      wakeBubble()
      scheduleAutoDim()
      return
    }
    if (!Settings.canDrawOverlays(context)) return

    mainHandler.post {
      if (isShowing || !Settings.canDrawOverlays(context)) return@post
      buildViews()

      val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
      }

      val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
          WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
          WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = bubbleX
        y = bubbleY
      }
      layoutParams = params

      try {
        windowManager.addView(rootContainer, params)
        isShowing = true
        isExpanded = false
        isTuckedOnEdge = false
        PythonRuntimeManager.setOverlayVisible(true)
        startObservingState()
        bubbleView?.resumeAnim()
        wakeBubble()
        scheduleAutoDim()
      } catch (_: Throwable) {
        cleanupViews()
      }
    }
  }

  fun hide() {
    mainHandler.post {
      if (!isShowing) return@post
      mainHandler.removeCallbacks(dimBubbleRunnable)
      slideAnimator?.cancel()
      slideAnimator = null
      hideKeyboardAndClearFocus()
      try {
        rootContainer?.let { windowManager.removeViewImmediate(it) }
      } catch (_: Throwable) {
      }
      cleanupViews()
      isShowing = false
      isExpanded = false
      isTuckedOnEdge = false
      PythonRuntimeManager.setOverlayVisible(false)
    }
  }

  private fun cleanupViews() {
    slideAnimator?.cancel()
    slideAnimator = null
    stateJob?.cancel()
    stateJob = null
    scope?.cancel()
    scope = null
    rootContainer = null
    bubbleView = null
    terminalPanel = null
    panelHeaderBar = null
    headerDivider = null
    inputDivider = null
    panelLed = null
    panelTitle = null
    onOffButton = null
    terminalScroll = null
    terminalText = null
    updateBanner = null
    updateLinkText = null
    updateJoinButton = null
    inputRowBar = null
    inputPromptView = null
    commandInput = null
    sendCommandButton = null
    currentUpdateUrl = null
    layoutParams = null
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun buildViews() {
    val monoFont = try {
      ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
    } catch (_: Exception) {
      Typeface.MONOSPACE
    }
    val displayFont = try {
      ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
    } catch (_: Exception) {
      Typeface.DEFAULT_BOLD
    }

    val container = FrameLayout(context).apply {
      clipChildren = false
      clipToPadding = false
      setOnTouchListener { _, event ->
        if (event.action == MotionEvent.ACTION_OUTSIDE && isExpanded) {
          setOverlayFocusable(false)
        }
        false
      }
    }

    // 1. Hand-Draggable A9X RGB Circular Floating Bubble (auto-dims & half-tucks into edge after 5s)
    val bubble = A9XFloatingBubbleView(context).apply {
      layoutParams = FrameLayout.LayoutParams(bubbleWidthPx, bubbleHeightPx)
      setVipMode(PythonRuntimeManager.isVipLaunchPermitted())
    }

    attachDragAndClick(
      target = bubble,
      isPanelHeader = false,
      onClick = {
        wakeBubble()
        expandToTerminal()
      },
    )

    // 2. Expanded Luxury Sovereign Mini-Terminal HUD
    val (screenW, screenH) = currentScreenSize()
    val panelW = minOf(screenW - dp(20), dp(342))
    val panelH = minOf((screenH * 0.58f).roundToInt(), dp(412))

    val panel = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      visibility = View.GONE
      layoutParams = FrameLayout.LayoutParams(panelW, panelH)
      background = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(
          Color.parseColor("#F50B111E"),
          Color.parseColor("#F7060912"),
        ),
      ).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(20).toFloat()
        setStroke(dp(2), Color.parseColor("#22D3EE"))
      }
      elevation = dp(18).toFloat()
      clipToOutline = true
    }

    val header = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(dp(12), dp(10), dp(10), dp(10))
      background = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(
          Color.parseColor("#131C30"),
          Color.parseColor("#1B2844"),
          Color.parseColor("#11192B"),
        ),
      ).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadii = floatArrayOf(
          dp(20).toFloat(), dp(20).toFloat(),
          dp(20).toFloat(), dp(20).toFloat(),
          0f, 0f, 0f, 0f,
        )
      }
    }

    val gripDot = TextView(context).apply {
      text = "⋮⋮"
      setTextColor(Color.parseColor("#94A3B8"))
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
      setPadding(0, 0, dp(7), 0)
    }
    header.addView(gripDot)

    val pLed = View(context).apply {
      val s = dp(9)
      layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = dp(7) }
      background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.parseColor("#34D399"))
        setStroke(dp(1), Color.parseColor("#66FFFFFF"))
      }
    }
    header.addView(pLed)

    val titleTv = TextView(context).apply {
      text = context.getString(R.string.app_name)
      typeface = displayFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.8f)
      letterSpacing = 0.02f
      setTextColor(Color.parseColor("#F8FAFC"))
      maxLines = 1
      ellipsize = TextUtils.TruncateAt.END
      layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }
    header.addView(titleTv)

    val toggleBtn = TextView(context).apply {
      text = "ON"
      typeface = displayFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
      setTextColor(Color.parseColor("#002819"))
      setPadding(dp(11), dp(5), dp(11), dp(5))
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
      ).apply { marginEnd = dp(6) }
      background = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(Color.parseColor("#34D399"), Color.parseColor("#00F59B")),
      ).apply {
        cornerRadius = dp(999).toFloat()
      }
      setOnClickListener {
        if (!IntegrityGuard.verifyOrExit(context)) return@setOnClickListener
        val status = PythonRuntimeManager.runnerStatus.value
        if (status == RunnerStatus.RUNNING || status == RunnerStatus.INSTALLING) {
          PythonRuntimeManager.stopPythonSession(context, keepOverlayIfShowing = true)
        } else {
          PythonRuntimeManager.startPythonSession(context)
        }
      }
    }
    header.addView(toggleBtn)

    val minBtn = TextView(context).apply {
      text = "─"
      typeface = Typeface.DEFAULT_BOLD
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
      setTextColor(Color.parseColor("#67E8F9"))
      gravity = Gravity.CENTER
      setPadding(dp(10), dp(4), dp(10), dp(4))
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
      ).apply { marginEnd = dp(5) }
      background = GradientDrawable().apply {
        cornerRadius = dp(999).toFloat()
        setColor(Color.parseColor("#1A22D3EE"))
        setStroke(dp(1), Color.parseColor("#4422D3EE"))
      }
      setOnClickListener { collapseToBubble() }
    }
    header.addView(minBtn)

    val closeBtn = TextView(context).apply {
      text = "✕"
      typeface = Typeface.DEFAULT_BOLD
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
      setTextColor(Color.parseColor("#CBD5E1"))
      gravity = Gravity.CENTER
      setPadding(dp(9), dp(4), dp(9), dp(4))
      background = GradientDrawable().apply {
        cornerRadius = dp(999).toFloat()
        setColor(Color.parseColor("#1A94A3B8"))
        setStroke(dp(1), Color.parseColor("#3394A3B8"))
      }
      setOnClickListener {
        PythonRuntimeManager.setFloatingModePreference(false)
        hide()
      }
    }
    header.addView(closeBtn)

    attachDragAndClick(
      target = header,
      isPanelHeader = true,
      onClick = {},
    )
    panel.addView(header)

    val topDivider = View(context).apply {
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        maxOf(1, dp(1)),
      )
      setBackgroundColor(Color.parseColor("#5522D3EE"))
    }
    panel.addView(topDivider)

    // Premium Cyber-Glass Update Notice Card (visible when ARIYAN_V5.txt provides a link)
    val banner = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      visibility = View.GONE
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
      ).apply {
        setMargins(dp(8), dp(6), dp(8), dp(4))
      }
      setPadding(dp(12), dp(10), dp(12), dp(10))
      background = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(
          Color.parseColor("#112138"),
          Color.parseColor("#1B1433"),
        ),
      ).apply {
        cornerRadius = dp(12).toFloat()
        setStroke(dp(1), Color.parseColor("#22D3EE"))
      }
    }

    val badgePill = TextView(context).apply {
      text = context.getString(R.string.update_badge)
      typeface = displayFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
      setTextColor(Color.parseColor("#FBBF24"))
      setPadding(dp(8), dp(2), dp(8), dp(2))
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
      ).apply { bottomMargin = dp(4) }
      background = GradientDrawable().apply {
        cornerRadius = dp(999).toFloat()
        setColor(Color.parseColor("#2CFBBF24"))
        setStroke(dp(1), Color.parseColor("#77FBBF24"))
      }
    }
    banner.addView(badgePill)

    val bannerTitle = TextView(context).apply {
      text = context.getString(R.string.update_title)
      typeface = displayFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
      setTextColor(Color.parseColor("#F8FAFC"))
    }
    banner.addView(bannerTitle)

    val bannerMsg = TextView(context).apply {
      text = context.getString(R.string.update_message)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
      setTextColor(Color.parseColor("#CBD5E1"))
      setPadding(0, dp(2), 0, dp(6))
    }
    banner.addView(bannerMsg)

    val linkBox = TextView(context).apply {
      typeface = monoFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
      setTextColor(Color.parseColor("#67E8F9"))
      maxLines = 1
      ellipsize = TextUtils.TruncateAt.END
      setPadding(dp(8), dp(6), dp(8), dp(6))
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
      ).apply { bottomMargin = dp(8) }
      background = GradientDrawable().apply {
        cornerRadius = dp(8).toFloat()
        setColor(Color.parseColor("#070D19"))
        setStroke(dp(1), Color.parseColor("#3322D3EE"))
      }
      setOnClickListener { openUpdateLink() }
    }
    banner.addView(linkBox)

    val bannerActions = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
    }
    val joinBtn = TextView(context).apply {
      text = context.getString(R.string.update_join_telegram)
      typeface = displayFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
      setTextColor(Color.parseColor("#00242B"))
      setPadding(dp(12), dp(6), dp(12), dp(6))
      background = GradientDrawable().apply {
        cornerRadius = dp(999).toFloat()
        setColor(Color.parseColor("#22D3EE"))
      }
      setOnClickListener { openUpdateLink() }
    }
    bannerActions.addView(joinBtn)

    val dismissBannerBtn = TextView(context).apply {
      text = context.getString(R.string.update_close)
      typeface = displayFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
      setTextColor(Color.parseColor("#94A3B8"))
      setPadding(dp(12), dp(6), dp(8), dp(6))
      setOnClickListener { PythonRuntimeManager.dismissUpdatePrompt() }
    }
    bannerActions.addView(dismissBannerBtn)
    banner.addView(bannerActions)
    panel.addView(banner)

    val scroll = ScrollView(context).apply {
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        0,
        1f,
      )
      setPadding(dp(9), dp(7), dp(9), dp(7))
      background = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(
          Color.parseColor("#04070F"),
          Color.parseColor("#050914"),
          Color.parseColor("#03060C"),
        ),
      )
    }
    val outTv = TextView(context).apply {
      typeface = monoFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.1f)
      setTextColor(Color.parseColor("#E2E8F0"))
      setLineSpacing(dp(2).toFloat(), 1.05f)
      layoutParams = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.WRAP_CONTENT,
      )
    }
    scroll.addView(outTv)
    panel.addView(scroll)

    val bottomDivider = View(context).apply {
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        maxOf(1, dp(1)),
      )
      setBackgroundColor(Color.parseColor("#4422D3EE"))
    }
    panel.addView(bottomDivider)

    val inputRow = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(dp(10), dp(7), dp(10), dp(9))
      background = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(
          Color.parseColor("#0E1525"),
          Color.parseColor("#0A0F1B"),
        ),
      ).apply {
        cornerRadii = floatArrayOf(
          0f, 0f, 0f, 0f,
          dp(20).toFloat(), dp(20).toFloat(),
          dp(20).toFloat(), dp(20).toFloat(),
        )
      }
    }

    val promptPrefix = TextView(context).apply {
      text = "›"
      typeface = monoFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
      setTextColor(Color.parseColor("#22D3EE"))
      setPadding(dp(2), 0, dp(7), 0)
    }
    inputRow.addView(promptPrefix)

    val edit = EditText(context).apply {
      hint = context.getString(R.string.command_hint)
      setHintTextColor(Color.parseColor("#64748B"))
      setTextColor(Color.parseColor("#F8FAFC"))
      typeface = monoFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
      isSingleLine = true
      inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
      imeOptions = EditorInfo.IME_ACTION_SEND
      setPadding(dp(10), dp(7), dp(10), dp(7))
      background = GradientDrawable().apply {
        cornerRadius = dp(10).toFloat()
        setColor(Color.parseColor("#121A2B"))
        setStroke(dp(1), Color.parseColor("#3322D3EE"))
      }
      layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

      setOnTouchListener { v, ev ->
        if (ev.action == MotionEvent.ACTION_UP) {
          setOverlayFocusable(true)
          v.requestFocus()
          val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
          imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
        }
        false
      }

      setOnEditorActionListener { _, actionId, _ ->
        if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
          submitOverlayCommand()
          true
        } else {
          false
        }
      }

      setOnKeyListener { _, keyCode, event ->
        if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
          hideKeyboardAndClearFocus()
          true
        } else {
          false
        }
      }
    }
    inputRow.addView(edit)

    val sendBtn = TextView(context).apply {
      text = "Send"
      typeface = displayFont
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
      setTextColor(Color.parseColor("#00242B"))
      setPadding(dp(14), dp(8), dp(14), dp(8))
      layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
      ).apply { marginStart = dp(7) }
      background = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(Color.parseColor("#00E5FF"), Color.parseColor("#00F59B")),
      ).apply {
        cornerRadius = dp(10).toFloat()
      }
      setOnClickListener { submitOverlayCommand() }
    }
    inputRow.addView(sendBtn)

    panel.addView(inputRow)

    container.addView(bubble)
    container.addView(panel)

    rootContainer = container
    bubbleView = bubble
    terminalPanel = panel
    panelHeaderBar = header
    headerDivider = topDivider
    inputDivider = bottomDivider
    panelLed = pLed
    panelTitle = titleTv
    onOffButton = toggleBtn
    terminalScroll = scroll
    terminalText = outTv
    updateBanner = banner
    updateLinkText = linkBox
    updateJoinButton = joinBtn
    inputRowBar = inputRow
    inputPromptView = promptPrefix
    commandInput = edit
    sendCommandButton = sendBtn
  }

  private fun openUpdateLink() {
    val targetUrl = currentUpdateUrl
    if (!targetUrl.isNullOrBlank()) {
      try {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(viewIntent)
      } catch (_: Throwable) {
      }
    }
  }

  private fun submitOverlayCommand() {
    val edit = commandInput ?: return
    val text = edit.text?.toString() ?: ""
    val status = PythonRuntimeManager.runnerStatus.value
    val running = status == RunnerStatus.RUNNING || status == RunnerStatus.INSTALLING
    if (!running && text.isBlank()) {
      hideKeyboardAndClearFocus()
      return
    }
    edit.setText("")
    PythonRuntimeManager.sendCommand(context, text)
    hideKeyboardAndClearFocus()
  }

  private fun setOverlayFocusable(focusable: Boolean) {
    val params = layoutParams ?: return
    val root = rootContainer ?: return
    val newFlags = if (focusable) {
      (params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()) or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
    } else {
      params.flags or
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
    }
    if (params.flags != newFlags) {
      params.flags = newFlags
      try {
        windowManager.updateViewLayout(root, params)
      } catch (_: Throwable) {
      }
    }
  }

  private fun hideKeyboardAndClearFocus() {
    commandInput?.let { edit ->
      edit.clearFocus()
      val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
      imm.hideSoftInputFromWindow(edit.windowToken, 0)
    }
    setOverlayFocusable(false)
  }

  private fun expandToTerminal() {
    mainHandler.removeCallbacks(dimBubbleRunnable)
    slideAnimator?.cancel()
    slideAnimator = null
    isExpanded = true
    isTuckedOnEdge = false
    bubbleView?.pauseAnim()
    bubbleView?.visibility = View.GONE
    terminalPanel?.apply {
      visibility = View.VISIBLE
      alpha = 0.65f
      scaleX = 0.92f
      scaleY = 0.92f
      animate()
        .alpha(1f)
        .scaleX(1f)
        .scaleY(1f)
        .setDuration(170L)
        .setInterpolator(DecelerateInterpolator())
        .start()
    }
    layoutParams?.let { params ->
      params.flags = params.flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv()
      params.x = panelX
      params.y = panelY
      try {
        rootContainer?.let { windowManager.updateViewLayout(it, params) }
      } catch (_: Throwable) {
      }
    }
    terminalScroll?.post { terminalScroll?.fullScroll(View.FOCUS_DOWN) }
  }

  private fun collapseToBubble() {
    hideKeyboardAndClearFocus()
    mainHandler.removeCallbacks(dimBubbleRunnable)
    slideAnimator?.cancel()
    slideAnimator = null
    isExpanded = false
    isTuckedOnEdge = false
    terminalPanel?.visibility = View.GONE
    bubbleView?.visibility = View.VISIBLE
    bubbleView?.resumeAnim()
    val (screenW, _) = currentScreenSize()
    val bubbleW = bubbleView?.bubbleWidthPx ?: dp(60)
    bubbleX = bubbleX.coerceIn(dp(6), (screenW - bubbleW - dp(6)).coerceAtLeast(dp(6)))
    layoutParams?.let { params ->
      params.flags = params.flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
      params.x = bubbleX
      params.y = bubbleY
      try {
        rootContainer?.let { windowManager.updateViewLayout(it, params) }
      } catch (_: Throwable) {
      }
    }
    wakeBubble()
    scheduleAutoDim()
  }

  private fun dockAndDimBubbleOnEdge() {
    if (isExpanded || !isShowing) return
    val bubble = bubbleView ?: return
    val params = layoutParams ?: return
    val (screenW, _) = currentScreenSize()
    val bubbleW = bubble.bubbleWidthPx
    val centerX = params.x + (bubbleW / 2)
    val dockLeft = centerX < (screenW / 2)
    val tuckedX = if (dockLeft) -(bubbleW / 2) else (screenW - (bubbleW / 2))

    isTuckedOnEdge = true
    bubble.setDimmed(true)
    bubble.animate()
      .alpha(0.28f)
      .setDuration(300L)
      .start()

    animateWindowX(fromX = params.x, toX = tuckedX, durationMs = 300L)
  }

  private fun wakeBubble() {
    mainHandler.removeCallbacks(dimBubbleRunnable)
    val bubble = bubbleView ?: return
    bubble.setDimmed(false)
    bubble.animate()
      .alpha(1f)
      .setDuration(150L)
      .start()

    val params = layoutParams ?: return
    val (screenW, _) = currentScreenSize()
    val bubbleW = bubble.bubbleWidthPx
    val minVisibleX = dp(8)
    val maxVisibleX = (screenW - bubbleW - dp(8)).coerceAtLeast(minVisibleX)

    if (isTuckedOnEdge || params.x < minVisibleX || params.x > maxVisibleX) {
      val untuckTargetX = if ((params.x + bubbleW / 2) < (screenW / 2)) minVisibleX else maxVisibleX
      isTuckedOnEdge = false
      bubbleX = untuckTargetX
      animateWindowX(fromX = params.x, toX = untuckTargetX, durationMs = 160L)
    }
  }

  private fun animateWindowX(fromX: Int, toX: Int, durationMs: Long) {
    slideAnimator?.cancel()
    if (fromX == toX) return
    val animator = ValueAnimator.ofInt(fromX, toX).apply {
      duration = durationMs
      interpolator = DecelerateInterpolator()
      addUpdateListener { anim ->
        val params = layoutParams ?: return@addUpdateListener
        val root = rootContainer ?: return@addUpdateListener
        if (!isShowing || isExpanded) return@addUpdateListener
        params.x = anim.animatedValue as Int
        try {
          windowManager.updateViewLayout(root, params)
        } catch (_: Throwable) {
        }
      }
    }
    slideAnimator = animator
    animator.start()
  }

  private fun scheduleAutoDim() {
    mainHandler.removeCallbacks(dimBubbleRunnable)
    if (!isExpanded && isShowing) {
      mainHandler.postDelayed(dimBubbleRunnable, 5_000L)
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun attachDragAndClick(
    target: View,
    isPanelHeader: Boolean,
    onClick: () -> Unit,
  ) {
    var downX = 0
    var downY = 0
    var touchStartRawX = 0f
    var touchStartRawY = 0f
    var dragging = false

    target.setOnTouchListener { _, event ->
      val params = layoutParams ?: return@setOnTouchListener false
      val root = rootContainer ?: return@setOnTouchListener false
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          if (!isPanelHeader) {
            slideAnimator?.cancel()
            wakeBubble()
          }
          downX = params.x
          downY = params.y
          touchStartRawX = event.rawX
          touchStartRawY = event.rawY
          dragging = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = (event.rawX - touchStartRawX).roundToInt()
          val dy = (event.rawY - touchStartRawY).roundToInt()
          if (!dragging && (abs(dx) > tapThreshold || abs(dy) > tapThreshold)) {
            dragging = true
          }
          if (dragging) {
            val (screenW, screenH) = currentScreenSize()
            val viewW = if (isPanelHeader) dp(54) else (bubbleView?.bubbleWidthPx ?: dp(60))
            val maxW = (screenW - viewW).coerceAtLeast(dp(60))
            val maxH = (screenH - dp(80)).coerceAtLeast(dp(80))
            val nx = (downX + dx).coerceIn(0, maxW)
            val ny = (downY + dy).coerceIn(dp(24), maxH)
            params.x = nx
            params.y = ny
            if (isPanelHeader) {
              panelX = nx
              panelY = ny
            } else {
              bubbleX = nx
              bubbleY = ny
            }
            try {
              windowManager.updateViewLayout(root, params)
            } catch (_: Throwable) {
            }
          }
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          if (!dragging && event.actionMasked == MotionEvent.ACTION_UP) {
            onClick()
          } else if (!isPanelHeader) {
            scheduleAutoDim()
          }
          true
        }
        else -> false
      }
    }
  }

  private fun startObservingState() {
    scope?.cancel()
    val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    scope = newScope

    stateJob = newScope.launch {
      launch {
        PythonRuntimeManager.runnerStatus.collect { status ->
          updateStatusAppearance(status)
        }
      }
      launch {
        PythonRuntimeManager.isVipActive.collect { vip ->
          bubbleView?.setVipMode(vip)
          updateStatusAppearance(PythonRuntimeManager.runnerStatus.value)
        }
      }
      launch {
        PythonRuntimeManager.updateTelegramUrl.collect { updateUrl ->
          currentUpdateUrl = updateUrl
          if (!updateUrl.isNullOrBlank()) {
            updateLinkText?.text = updateUrl
            updateBanner?.visibility = View.VISIBLE
            if (!isExpanded && isShowing) {
              expandToTerminal()
            }
          } else {
            updateBanner?.visibility = View.GONE
          }
        }
      }
      launch {
        PythonRuntimeManager.terminalLines.collectLatest { lines ->
          val tv = terminalText ?: return@collectLatest
          val scroll = terminalScroll ?: return@collectLatest
          val recent = if (lines.size > 80) lines.takeLast(80) else lines
          val combined = withContext(Dispatchers.Default) {
            val ssb = SpannableStringBuilder()
            recent.forEachIndexed { idx, line ->
              ssb.append(AnsiParser.parseToSpannable(line.rawText))
              if (idx < recent.lastIndex) {
                ssb.append('\n')
              }
            }
            ssb
          }
          if (terminalText === tv) {
            tv.text = combined
            if (isExpanded) {
              scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
          }
          delay(90L)
        }
      }
    }
  }

  private fun updateStatusAppearance(status: RunnerStatus) {
    val active = status == RunnerStatus.RUNNING || status == RunnerStatus.INSTALLING
    val isVip = PythonRuntimeManager.isVipLaunchPermitted()
    val ledColor = when (status) {
      RunnerStatus.IDLE -> if (isVip) Color.parseColor("#FFE599") else Color.parseColor("#22D3EE")
      RunnerStatus.INSTALLING -> Color.parseColor("#FBBF24")
      RunnerStatus.RUNNING -> Color.parseColor("#34D399")
      RunnerStatus.STOPPED -> Color.parseColor("#94A3B8")
      RunnerStatus.ERROR -> Color.parseColor("#FB7185")
    }
    val borderColor = if (isVip && status != RunnerStatus.ERROR) Color.parseColor("#FFE599") else ledColor

    bubbleView?.setVipMode(isVip)
    bubbleView?.setStatus(status)
    (panelLed?.background as? GradientDrawable)?.setColor(ledColor)

    (terminalPanel?.background as? GradientDrawable)?.apply {
      colors = if (isVip) {
        intArrayOf(Color.parseColor("#F8151006"), Color.parseColor("#F7070910"))
      } else {
        intArrayOf(Color.parseColor("#F50B111E"), Color.parseColor("#F7060912"))
      }
      setStroke(dp(if (isVip) 2 else 2), borderColor)
    }

    (panelHeaderBar?.background as? GradientDrawable)?.apply {
      colors = if (isVip) {
        intArrayOf(
          Color.parseColor("#2B1F08"),
          Color.parseColor("#181322"),
          Color.parseColor("#221907"),
        )
      } else {
        intArrayOf(
          Color.parseColor("#131C30"),
          Color.parseColor("#1B2844"),
          Color.parseColor("#11192B"),
        )
      }
    }

    headerDivider?.setBackgroundColor(
      if (isVip) Color.parseColor("#66FFD166") else Color.parseColor("#5522D3EE"),
    )
    inputDivider?.setBackgroundColor(
      if (isVip) Color.parseColor("#55FFD166") else Color.parseColor("#4422D3EE"),
    )

    (inputRowBar?.background as? GradientDrawable)?.apply {
      colors = if (isVip) {
        intArrayOf(Color.parseColor("#151007"), Color.parseColor("#0B0905"))
      } else {
        intArrayOf(Color.parseColor("#0E1525"), Color.parseColor("#0A0F1B"))
      }
    }
    inputPromptView?.setTextColor(if (isVip) Color.parseColor("#FFE599") else Color.parseColor("#22D3EE"))
    (commandInput?.background as? GradientDrawable)?.apply {
      setColor(if (isVip) Color.parseColor("#191309") else Color.parseColor("#121A2B"))
      setStroke(dp(1), if (isVip) Color.parseColor("#4DFFDF88") else Color.parseColor("#3322D3EE"))
    }
    sendCommandButton?.apply {
      setTextColor(if (isVip) Color.parseColor("#261700") else Color.parseColor("#00242B"))
      (background as? GradientDrawable)?.colors = if (isVip) {
        intArrayOf(Color.parseColor("#F7E7B4"), Color.parseColor("#FFD166"))
      } else {
        intArrayOf(Color.parseColor("#00E5FF"), Color.parseColor("#00F59B"))
      }
    }

    val appLabel = context.getString(R.string.app_name)
    val prefix = if (isVip) "$appLabel · VIP" else appLabel
    panelTitle?.setTextColor(if (isVip) Color.parseColor("#F7E7B4") else Color.parseColor("#F8FAFC"))
    panelTitle?.text = when (status) {
      RunnerStatus.IDLE -> "$prefix · Ready"
      RunnerStatus.INSTALLING -> "$prefix · Installing"
      RunnerStatus.RUNNING -> "$prefix · Running"
      RunnerStatus.STOPPED -> "$prefix · Stopped"
      RunnerStatus.ERROR -> "$prefix · Error"
    }

    onOffButton?.apply {
      if (active) {
        text = "OFF"
        setTextColor(Color.parseColor("#FFFFFF"))
        (background as? GradientDrawable)?.colors = intArrayOf(
          Color.parseColor("#FB7185"),
          Color.parseColor("#E11D48"),
        )
      } else {
        text = "ON"
        setTextColor(Color.parseColor("#002819"))
        (background as? GradientDrawable)?.colors = intArrayOf(
          Color.parseColor("#34D399"),
          Color.parseColor("#00F59B"),
        )
      }
    }
  }

  private fun dp(value: Int): Int {
    return (value * context.resources.displayMetrics.density).roundToInt()
  }
}
