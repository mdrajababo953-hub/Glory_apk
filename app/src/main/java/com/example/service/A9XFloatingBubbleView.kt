package com.example.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.python.RunnerStatus
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom Canvas view rendering the flagship A9X floating overlay emblem:
 * - Outer atmospheric halo & counter-rotating Sovereign constellation arc
 * - Continuously spinning multi-color metallic/RGB sweep bezel
 * - Sculpted gradient obsidian core with upper glass specular dome & metallic inner rim
 * - Crisp "A9X" typography with luminous jewel-cut status indicator
 * - In VIP mode: champagne-gold resonance & delicate 3-stream cascading aura droplets
 */
class A9XFloatingBubbleView(context: Context) : View(context) {

  private val density = context.resources.displayMetrics.density
  private fun dpF(v: Float): Float = v * density
  private fun spF(v: Float): Float = v * context.resources.displayMetrics.scaledDensity

  val bubbleWidthPx: Int = dpF(66f).toInt()
  val bubbleHeightPx: Int = dpF(84f).toInt()
  private val ringOuterRadiusPx: Float = dpF(26.5f)
  private val ringStrokePx: Float = dpF(4.6f)
  private val centerYOffsetPx: Float = dpF(32f)

  private var isVipMode: Boolean = false
  private var isDimmedMode: Boolean = false
  private var runnerStatus: RunnerStatus = RunnerStatus.IDLE

  private var spinAngle: Float = 0f
  private var rainPhase: Float = 0f
  private var isAttachedAndVisible: Boolean = false

  private val sweepMatrix = Matrix()
  private val crownRect = RectF()
  private val glassDomeRect = RectF()

  private var ringShader: SweepGradient? = null
  private var vipRingShader: SweepGradient? = null
  private var crownShader: SweepGradient? = null
  private var outerHaloShader: RadialGradient? = null
  private var vipHaloShader: RadialGradient? = null
  private var discBodyShader: LinearGradient? = null
  private var glassDomeShader: LinearGradient? = null
  private var shaderCx: Float = -1f
  private var shaderCy: Float = -1f

  private val ringGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
  }
  private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
  }
  private val crownArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
    strokeWidth = dpF(1.4f)
  }
  private val outerAuraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
  }
  private val innerDiscPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
  }
  private val glassDomePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
  }
  private val innerBevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = dpF(1.15f)
  }
  private val a9xTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textAlign = Paint.Align.CENTER
    textSize = spF(14.2f)
    letterSpacing = 0.05f
    typeface = try {
      ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
    } catch (_: Exception) {
      Typeface.DEFAULT_BOLD
    }
  }
  private val dotHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
  }
  private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
  }
  private val dotCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    color = Color.parseColor("#CCFFFFFF")
  }
  private val dropletPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    strokeCap = Paint.Cap.ROUND
  }
  private val dropletTipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
  }

  private val spinAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
    duration = 2800L
    repeatCount = ValueAnimator.INFINITE
    repeatMode = ValueAnimator.RESTART
    interpolator = LinearInterpolator()
    addUpdateListener { anim ->
      spinAngle = anim.animatedValue as Float
      invalidate()
    }
  }

  private val rainAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
    duration = 2500L
    repeatCount = ValueAnimator.INFINITE
    repeatMode = ValueAnimator.RESTART
    interpolator = LinearInterpolator()
    addUpdateListener { anim ->
      rainPhase = anim.animatedValue as Float
      if (isVipMode && !isDimmedMode) {
        invalidate()
      }
    }
  }

  init {
    isClickable = true
    isFocusable = false
  }

  fun setVipMode(vip: Boolean) {
    if (isVipMode == vip) return
    isVipMode = vip
    spinAnimator.duration = if (vip) 2050L else 2800L
    updateAnimatorsState()
    invalidate()
  }

  fun setDimmed(dimmed: Boolean) {
    if (isDimmedMode == dimmed) return
    isDimmedMode = dimmed
    updateAnimatorsState()
    invalidate()
  }

  fun setStatus(status: RunnerStatus) {
    if (runnerStatus == status) return
    runnerStatus = status
    invalidate()
  }

  fun resumeAnim() {
    isAttachedAndVisible = true
    updateAnimatorsState()
  }

  fun pauseAnim() {
    isAttachedAndVisible = false
    spinAnimator.pause()
    rainAnimator.pause()
  }

  private fun updateAnimatorsState() {
    if (!isAttachedAndVisible || visibility != VISIBLE) {
      spinAnimator.pause()
      rainAnimator.pause()
      return
    }
    if (!spinAnimator.isStarted) {
      spinAnimator.start()
    } else if (spinAnimator.isPaused) {
      spinAnimator.resume()
    }
    if (isVipMode && !isDimmedMode) {
      if (!rainAnimator.isStarted) {
        rainAnimator.start()
      } else if (rainAnimator.isPaused) {
        rainAnimator.resume()
      }
    } else {
      rainAnimator.pause()
    }
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    setMeasuredDimension(bubbleWidthPx, bubbleHeightPx)
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    isAttachedAndVisible = visibility == VISIBLE
    updateAnimatorsState()
  }

  override fun onDetachedFromWindow() {
    isAttachedAndVisible = false
    spinAnimator.cancel()
    rainAnimator.cancel()
    super.onDetachedFromWindow()
  }

  override fun onVisibilityChanged(changedView: View, visibility: Int) {
    super.onVisibilityChanged(changedView, visibility)
    isAttachedAndVisible = visibility == VISIBLE && isAttachedToWindow
    updateAnimatorsState()
  }

  private fun ensureShaders(cx: Float, cy: Float) {
    if (shaderCx == cx && shaderCy == cy && ringShader != null) return
    shaderCx = cx
    shaderCy = cy

    val standardColors = intArrayOf(
      Color.parseColor("#00E5FF"),
      Color.parseColor("#00F59B"),
      Color.parseColor("#FBBF24"),
      Color.parseColor("#EC4899"),
      Color.parseColor("#A855F7"),
      Color.parseColor("#00E5FF"),
    )
    ringShader = SweepGradient(cx, cy, standardColors, null)

    val vipColors = intArrayOf(
      Color.parseColor("#F7E7B4"),
      Color.parseColor("#FFD166"),
      Color.parseColor("#00F59B"),
      Color.parseColor("#00E5FF"),
      Color.parseColor("#A855F7"),
      Color.parseColor("#EC4899"),
      Color.parseColor("#F7E7B4"),
    )
    vipRingShader = SweepGradient(cx, cy, vipColors, null)

    val crownColors = intArrayOf(
      Color.parseColor("#FFF7E7B4"),
      Color.parseColor("#00FFFFFF"),
      Color.parseColor("#AA00E5FF"),
      Color.parseColor("#00FFFFFF"),
      Color.parseColor("#FFF7E7B4"),
    )
    crownShader = SweepGradient(cx, cy, crownColors, null)

    val auraRadius = ringOuterRadiusPx + dpF(6.5f)
    outerHaloShader = RadialGradient(
      cx,
      cy,
      auraRadius,
      intArrayOf(
        Color.parseColor("#5200E5FF"),
        Color.parseColor("#2400F59B"),
        Color.TRANSPARENT,
      ),
      floatArrayOf(0.50f, 0.80f, 1f),
      Shader.TileMode.CLAMP,
    )
    vipHaloShader = RadialGradient(
      cx,
      cy,
      auraRadius,
      intArrayOf(
        Color.parseColor("#7FFFD166"),
        Color.parseColor("#4400E5FF"),
        Color.TRANSPARENT,
      ),
      floatArrayOf(0.46f, 0.78f, 1f),
      Shader.TileMode.CLAMP,
    )

    val innerRadius = ringOuterRadiusPx - ringStrokePx + dpF(0.6f)
    discBodyShader = LinearGradient(
      cx,
      cy - innerRadius,
      cx,
      cy + innerRadius,
      intArrayOf(
        Color.parseColor("#161F31"),
        Color.parseColor("#0A101C"),
        Color.parseColor("#05080F"),
      ),
      floatArrayOf(0f, 0.52f, 1f),
      Shader.TileMode.CLAMP,
    )

    glassDomeShader = LinearGradient(
      cx,
      cy - innerRadius,
      cx,
      cy + dpF(2f),
      intArrayOf(
        Color.parseColor("#38FFFFFF"),
        Color.parseColor("#0CFFFFFF"),
        Color.TRANSPARENT,
      ),
      floatArrayOf(0f, 0.65f, 1f),
      Shader.TileMode.CLAMP,
    )
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    val cx = width / 2f
    val cy = centerYOffsetPx
    ensureShaders(cx, cy)

    // 1. Subtle atmospheric aura halo
    outerAuraPaint.shader = if (isVipMode) vipHaloShader else outerHaloShader
    outerAuraPaint.alpha = when {
      isDimmedMode -> 95
      isVipMode -> 240
      runnerStatus == RunnerStatus.RUNNING -> 205
      else -> 150
    }
    canvas.drawCircle(cx, cy, ringOuterRadiusPx + dpF(6f), outerAuraPaint)

    // 2. VIP cascading prism/gold aura micro-droplets
    if (isVipMode && !isDimmedMode) {
      drawVipColorRain(canvas, cx, cy)
    }

    // 3. Counter-rotating Sovereign outer crown orbit arc
    if (!isDimmedMode) {
      val crownRadius = ringOuterRadiusPx + dpF(2.4f)
      crownRect.set(cx - crownRadius, cy - crownRadius, cx + crownRadius, cy + crownRadius)
      val cShader = crownShader
      if (cShader != null) {
        sweepMatrix.setRotate(-spinAngle * 0.75f, cx, cy)
        cShader.setLocalMatrix(sweepMatrix)
      }
      crownArcPaint.shader = cShader
      crownArcPaint.alpha = if (isVipMode) 220 else 115
      val arcSweep = if (isVipMode) 76f else 54f
      val baseAngle = (-spinAngle * 0.75f)
      canvas.drawArc(crownRect, baseAngle, arcSweep, false, crownArcPaint)
      canvas.drawArc(crownRect, baseAngle + 180f, arcSweep, false, crownArcPaint)
    }

    // 4. Primary rotating metallic / RGB outer sweep bezel
    val activeSweep = if (isVipMode) vipRingShader else ringShader
    if (activeSweep != null) {
      sweepMatrix.setRotate(spinAngle, cx, cy)
      activeSweep.setLocalMatrix(sweepMatrix)
    }

    val ringRadius = ringOuterRadiusPx - ringStrokePx * 0.5f
    ringGlowPaint.shader = activeSweep
    ringGlowPaint.strokeWidth = ringStrokePx + dpF(if (isVipMode) 3.8f else 2.5f)
    ringGlowPaint.alpha = if (isVipMode) 125 else 78
    canvas.drawCircle(cx, cy, ringRadius, ringGlowPaint)

    ringPaint.shader = activeSweep
    ringPaint.strokeWidth = ringStrokePx
    ringPaint.alpha = 255
    canvas.drawCircle(cx, cy, ringRadius, ringPaint)

    // 5. Sculpted dark obsidian core disc + curved specular glass dome reflection
    val innerRadius = ringOuterRadiusPx - ringStrokePx + dpF(0.6f)
    innerDiscPaint.shader = discBodyShader
    canvas.drawCircle(cx, cy, innerRadius, innerDiscPaint)

    val domePad = dpF(2.2f)
    glassDomeRect.set(
      cx - innerRadius + domePad,
      cy - innerRadius + dpF(1.2f),
      cx + innerRadius - domePad,
      cy + dpF(2f),
    )
    glassDomePaint.shader = glassDomeShader
    canvas.drawOval(glassDomeRect, glassDomePaint)

    innerBevelPaint.color = if (isVipMode) {
      Color.parseColor("#88FFE599")
    } else {
      Color.parseColor("#44E2E8F0")
    }
    canvas.drawCircle(cx, cy, innerRadius - dpF(0.6f), innerBevelPaint)

    // 6. Crisp "A9X" emblem typography
    a9xTextPaint.color = if (isVipMode) Color.parseColor("#FBF3DC") else Color.parseColor("#F8FAFC")
    a9xTextPaint.setShadowLayer(
      dpF(if (isVipMode) 3.5f else 2f),
      0f,
      dpF(1f),
      if (isVipMode) Color.parseColor("#66FFD166") else Color.parseColor("#5500E5FF"),
    )
    val textMetrics = a9xTextPaint.fontMetrics
    val baselineAdjust = -(textMetrics.ascent + textMetrics.descent) / 2f
    canvas.drawText("A9X", cx, cy - dpF(4.2f) + baselineAdjust, a9xTextPaint)

    // 7. Jewel-cut status orb with glowing inner core
    val dotCenterY = cy + dpF(10.2f)
    val dotColor = when (runnerStatus) {
      RunnerStatus.ERROR -> Color.parseColor("#FB7185")
      RunnerStatus.RUNNING -> Color.parseColor("#34D399")
      else -> Color.parseColor("#FBBF24")
    }
    dotPaint.color = if (isVipMode && runnerStatus == RunnerStatus.IDLE) {
      Color.parseColor("#FFE599")
    } else {
      dotColor
    }
    val pulse = if (isVipMode || runnerStatus == RunnerStatus.RUNNING) {
      0.86f + 0.26f * sin(rainPhase * (2f * Math.PI.toFloat()))
    } else {
      1f
    }
    dotHaloPaint.color = dotPaint.color
    dotHaloPaint.alpha = if (isVipMode) 96 else 56
    canvas.drawCircle(cx, dotCenterY, dpF(5.6f) * pulse, dotHaloPaint)
    canvas.drawCircle(cx, dotCenterY, dpF(3.5f), dotPaint)
    canvas.drawCircle(cx - dpF(0.8f), dotCenterY - dpF(0.8f), dpF(1.25f), dotCorePaint)
  }

  private fun drawVipColorRain(canvas: Canvas, cx: Float, cy: Float) {
    val dropSpecs = arrayOf(
      Triple(-dpF(7.8f), 0.00f, Color.parseColor("#00E5FF") to Color.parseColor("#FFE599")),
      Triple(dpF(0.4f), 0.34f, Color.parseColor("#FFE599") to Color.parseColor("#00F59B")),
      Triple(dpF(8.2f), 0.66f, Color.parseColor("#EC4899") to Color.parseColor("#00E5FF")),
    )
    val bottomEdgeY = cy + ringOuterRadiusPx - dpF(2.5f)
    val maxTravel = (height - bottomEdgeY - dpF(4f)).coerceAtLeast(dpF(10f))

    for ((xOffset, phaseShift, colorPair) in dropSpecs) {
      val localT = (rainPhase + phaseShift) % 1f
      if (localT < 0.08f || localT > 0.72f) continue
      val p = (localT - 0.08f) / 0.64f
      val alphaFactor = when {
        p < 0.22f -> p / 0.22f
        p > 0.65f -> (1f - p) / 0.35f
        else -> 1f
      }.coerceIn(0f, 1f)

      val dropX = cx + xOffset
      val headY = bottomEdgeY + p * maxTravel
      val tailY = (headY - dpF(8f)).coerceAtLeast(bottomEdgeY - dpF(2f))
      val dropAlpha = (alphaFactor * 225f).toInt().coerceIn(0, 255)

      dropletPaint.shader = LinearGradient(
        dropX,
        tailY,
        dropX,
        headY,
        intArrayOf(
          Color.TRANSPARENT,
          Color.argb((dropAlpha * 0.72f).toInt(), Color.red(colorPair.first), Color.green(colorPair.first), Color.blue(colorPair.first)),
          Color.argb(dropAlpha, Color.red(colorPair.second), Color.green(colorPair.second), Color.blue(colorPair.second)),
        ),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
      )
      dropletPaint.strokeWidth = dpF(2.4f)
      canvas.drawLine(dropX, tailY, dropX, headY, dropletPaint)

      dropletTipPaint.color = colorPair.second
      dropletTipPaint.alpha = dropAlpha
      canvas.drawCircle(dropX, headY, dpF(1.75f), dropletTipPaint)
    }

    val topT = (rainPhase + 0.27f) % 1f
    if (topT in 0.10f..0.46f) {
      val tp = (topT - 0.10f) / 0.36f
      val tAlpha = ((1f - kotlin.math.abs(tp - 0.5f) * 2f) * 230f).toInt().coerceIn(0, 255)
      val arcAngleDeg = -125f + tp * 70f
      val rad = Math.toRadians(arcAngleDeg.toDouble())
      val px = cx + (ringOuterRadiusPx + dpF(2.5f)) * cos(rad).toFloat()
      val py = cy + (ringOuterRadiusPx + dpF(2.5f)) * sin(rad).toFloat() - dpF(2f) * (1f - tp)
      dropletTipPaint.color = Color.parseColor("#F7E7B4")
      dropletTipPaint.alpha = tAlpha
      canvas.drawCircle(px, py, dpF(1.85f), dropletTipPaint)
    }
  }
}
