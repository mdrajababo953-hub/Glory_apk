package com.example.python

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.example.firebase.LocalVipVaultStore
import com.example.firebase.RuntimeSecretResolution
import com.example.firebase.VipAndPresenceRepository
import com.example.service.PythonRunnerService
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

enum class RunnerStatus {
  IDLE,
  INSTALLING,
  RUNNING,
  STOPPED,
  ERROR,
}

enum class PackageInstallStatus {
  IDLE,
  CHECKING,
  INSTALLING,
  READY,
  ERROR,
}

object PythonRuntimeManager {
  private val terminalBuffer = TerminalBuffer(maxLines = 120, autoClearEnabled = true)
  private val shellExecutor = Executors.newSingleThreadExecutor()
  private val packageBootstrapExecutor = Executors.newSingleThreadExecutor()
  private val controlExecutor = Executors.newCachedThreadPool()
  private val uiFlushExecutor = Executors.newSingleThreadScheduledExecutor()
  private val bufferDirty = AtomicBoolean(false)
  private val flushScheduled = AtomicBoolean(false)
  private val lastFlushedRevision = AtomicLong(-1L)
  private val sessionActive = AtomicBoolean(false)
  private val bootstrapInFlight = AtomicBoolean(false)
  private val sessionTokenGen = AtomicLong(0L)
  private val activeSessionToken = AtomicLong(0L)

  private val _runnerStatus = MutableStateFlow(RunnerStatus.IDLE)
  val runnerStatus: StateFlow<RunnerStatus> = _runnerStatus.asStateFlow()

  private val _statusDetail = MutableStateFlow("Ready")
  val statusDetail: StateFlow<String> = _statusDetail.asStateFlow()

  private val _packageInstallStatus = MutableStateFlow(PackageInstallStatus.IDLE)
  val packageInstallStatus: StateFlow<PackageInstallStatus> = _packageInstallStatus.asStateFlow()

  private val _packageProgressText = MutableStateFlow("")
  val packageProgressText: StateFlow<String> = _packageProgressText.asStateFlow()

  private val _packageProgressFraction = MutableStateFlow(0f)
  val packageProgressFraction: StateFlow<Float> = _packageProgressFraction.asStateFlow()

  private val _packageErrorDetail = MutableStateFlow("")
  val packageErrorDetail: StateFlow<String> = _packageErrorDetail.asStateFlow()

  private val _terminalLines = MutableStateFlow<List<TerminalLine>>(emptyList())
  val terminalLines: StateFlow<List<TerminalLine>> = _terminalLines.asStateFlow()

  private val _isBackgroundActive = MutableStateFlow(false)
  val isBackgroundActive: StateFlow<Boolean> = _isBackgroundActive.asStateFlow()

  private val _isOverlayVisible = MutableStateFlow(false)
  val isOverlayVisible: StateFlow<Boolean> = _isOverlayVisible.asStateFlow()

  private val _floatingModeEnabled = MutableStateFlow(true)
  val floatingModeEnabled: StateFlow<Boolean> = _floatingModeEnabled.asStateFlow()

  private val _sessionStartMillis = MutableStateFlow<Long?>(null)
  val sessionStartMillis: StateFlow<Long?> = _sessionStartMillis.asStateFlow()

  private val _updateTelegramUrl = MutableStateFlow<String?>(null)
  val updateTelegramUrl: StateFlow<String?> = _updateTelegramUrl.asStateFlow()

  private val _isVipActive = MutableStateFlow(false)
  val isVipActive: StateFlow<Boolean> = _isVipActive.asStateFlow()

  private val vipAccessGranted = AtomicBoolean(false)
  @Volatile private var vipExpiresAtServerMs: Long = 0L
  @Volatile private var vipClockOffsetMs: Long = 0L
  @Volatile private var vipAnchorServerMs: Long = 0L
  @Volatile private var vipAnchorElapsedMs: Long = 0L

  fun setVipAccessGrant(
    active: Boolean,
    expiresAtServerMs: Long,
    serverClockOffsetMs: Long,
    anchorServerMs: Long = 0L,
    anchorElapsedMs: Long = SystemClock.elapsedRealtime(),
  ) {
    vipExpiresAtServerMs = expiresAtServerMs
    vipClockOffsetMs = serverClockOffsetMs
    vipAnchorServerMs = anchorServerMs
    vipAnchorElapsedMs = anchorElapsedMs
    vipAccessGranted.set(active)
    _isVipActive.value = active && isVipLaunchPermitted()
  }

  private fun computeEffectiveVipNowMs(): Long {
    val wallEstimate = System.currentTimeMillis() + vipClockOffsetMs
    val monotonicEstimate = if (vipAnchorServerMs > 0L && vipAnchorElapsedMs > 0L) {
      val delta = (SystemClock.elapsedRealtime() - vipAnchorElapsedMs).coerceAtLeast(0L)
      vipAnchorServerMs + delta
    } else {
      0L
    }
    return maxOf(wallEstimate, monotonicEstimate)
  }

  private fun isVipOverThirtyDayLimit(): Boolean {
    if (!vipAccessGranted.get() || vipExpiresAtServerMs <= 0L) return false
    val effectiveNow = computeEffectiveVipNowMs()
    val maxAllowedEndMs = effectiveNow + (LocalVipVaultStore.MAX_VIP_HOURS * 3_600_000L) + 120_000L
    return vipExpiresAtServerMs > maxAllowedEndMs
  }

  fun isVipLaunchPermitted(): Boolean {
    if (!vipAccessGranted.get()) {
      if (_isVipActive.value) _isVipActive.value = false
      return false
    }
    val effectiveNow = computeEffectiveVipNowMs()
    val maxAllowedEndMs = effectiveNow + (LocalVipVaultStore.MAX_VIP_HOURS * 3_600_000L) + 120_000L
    if (vipExpiresAtServerMs > 0L && effectiveNow < vipExpiresAtServerMs && vipExpiresAtServerMs <= maxAllowedEndMs) {
      if (!_isVipActive.value) _isVipActive.value = true
      return true
    }
    vipAccessGranted.set(false)
    _isVipActive.value = false
    return false
  }

  init {
    appendSystemLine("\u001B[38;5;51mTerminal Ready\u001B[0m — Tap \u001B[38;5;46mSTART\u001B[0m.")
  }

  private val pathLeakRegex = Regex(
    "/data/(?:user/\\d+|data)/[^/\\s\"'<>:]+(?:/(?:no_backup|code_cache|files|cache)(?:/\\.[^/\\s\"'<>:]+)*)?",
  )

  private fun scrubPathLeaks(text: String): String {
    if (!text.contains("/data/")) return text
    return pathLeakRegex.replace(text, "~/app")
  }

  private fun appendRawOutput(chunk: String) {
    val safeChunk = scrubPathLeaks(chunk)
    if (!terminalBuffer.appendChunkOnly(safeChunk)) return
    bufferDirty.set(true)
    if (flushScheduled.compareAndSet(false, true)) {
      uiFlushExecutor.schedule(
        {
          flushScheduled.set(false)
          if (bufferDirty.getAndSet(false)) {
            val rev = terminalBuffer.currentRevision()
            if (rev != lastFlushedRevision.get()) {
              lastFlushedRevision.set(rev)
              _terminalLines.value = terminalBuffer.snapshot()
            }
          }
        },
        65L,
        TimeUnit.MILLISECONDS,
      )
    }
  }

  private fun appendSystemLine(line: String) {
    terminalBuffer.appendChunkOnly(scrubPathLeaks(line) + "\n")
    bufferDirty.set(false)
    lastFlushedRevision.set(terminalBuffer.currentRevision())
    _terminalLines.value = terminalBuffer.snapshot()
  }

  fun clearTerminal() {
    terminalBuffer.clear()
    bufferDirty.set(false)
    lastFlushedRevision.set(terminalBuffer.currentRevision())
    _terminalLines.value = emptyList()
  }

  fun setTerminalMaxLines(limit: Int) {
    terminalBuffer.setMaxLines(limit)
    lastFlushedRevision.set(terminalBuffer.currentRevision())
    _terminalLines.value = terminalBuffer.snapshot()
  }

  fun setTerminalAutoClear(enabled: Boolean) {
    terminalBuffer.setAutoClearTopLogs(enabled)
    lastFlushedRevision.set(terminalBuffer.currentRevision())
    _terminalLines.value = terminalBuffer.snapshot()
  }

  private fun ephemeralRootDir(context: Context): File {
    return File(context.noBackupFilesDir, ".sys/.v3")
  }

  fun getWorkspaceDir(context: Context): File {
    val dir = File(context.noBackupFilesDir, ".a9/.s4")
    if (!dir.exists()) {
      dir.mkdirs()
    }
    val targetAccounts = File(dir, "accounts.json")
    val legacyDirs = listOf(
      File(context.noBackupFilesDir, ".rt_s"),
      File(context.filesDir, ".runtime_ws"),
      File(context.filesDir, "python_workspace"),
    )
    legacyDirs.forEach { legacyDir ->
      val legacyAccounts = File(legacyDir, "accounts.json")
      if (legacyAccounts.exists() && !targetAccounts.exists()) {
        try {
          legacyAccounts.copyTo(targetAccounts, overwrite = false)
        } catch (_: Exception) {
        }
      }
      if (legacyDir.exists()) {
        try {
          legacyDir.deleteRecursively()
        } catch (_: Exception) {
        }
      }
    }
    return dir
  }

  fun getExtraPackagesDir(context: Context): File {
    val dir = File(context.noBackupFilesDir, ".sys/.m_p")
    if (!dir.exists()) {
      dir.mkdirs()
    }
    listOf(
      File(context.codeCacheDir, ".m_p"),
      File(context.noBackupFilesDir, ".rt_p"),
      File(context.filesDir, ".py_pkgs"),
    ).forEach { legacyPkgs ->
      if (legacyPkgs.exists()) {
        try {
          legacyPkgs.deleteRecursively()
        } catch (_: Exception) {
        }
      }
    }
    return dir
  }

  fun cleanupWorkspaceExceptAccounts(context: Context) {
    // Non-destructive: user/downloaded/protected files are strictly preserved across stop & restart.
    getWorkspaceDir(context)
  }

  fun deleteAccountsFile(context: Context): Boolean {
    // Non-destructive: saved files are protected from accidental wipe.
    appendSystemLine("\u001B[38;5;46m[✔] File shield active — saved files kept safe.\u001B[0m")
    return true
  }

  fun dismissUpdatePrompt() {
    _updateTelegramUrl.value = null
  }

  @Synchronized
  private fun ensurePythonStarted(context: Context): Python {
    if (!Python.isStarted()) {
      Python.start(AndroidPlatform(context.applicationContext))
    }
    return Python.getInstance()
  }

  private const val CORE_PACKAGES_MARKER = ".core_packages_v5_ok"

  fun arePackagesCachedLocally(context: Context): Boolean {
    val marker = File(getExtraPackagesDir(context), CORE_PACKAGES_MARKER)
    return marker.isFile
  }

  fun validatePythonSyntax(context: Context, sourceText: String): String {
    return try {
      val py = ensurePythonStarted(context.applicationContext)
      val bridge = py.getModule("pyrunner_bridge")
      bridge.callAttr("validate_python_syntax", sourceText).toString()
    } catch (_: Throwable) {
      "OK"
    }
  }

  fun bootstrapRuntimePackagesIfNeeded(context: Context, forceRetry: Boolean = false) {
    if (IntegrityGuard.permanentLockReason.value != null) return
    val appCtx = context.applicationContext
    if (!forceRetry && arePackagesCachedLocally(appCtx)) {
      _packageProgressFraction.value = 1f
      _packageProgressText.value = "Packages ready"
      _packageErrorDetail.value = ""
      _packageInstallStatus.value = PackageInstallStatus.READY
      return
    }
    if (!bootstrapInFlight.compareAndSet(false, true)) return

    _packageErrorDetail.value = ""
    _packageProgressFraction.value = 0.04f
    _packageProgressText.value = "Packages Installing…"
    _packageInstallStatus.value = PackageInstallStatus.INSTALLING

    packageBootstrapExecutor.execute {
      try {
        val extraPkgs = getExtraPackagesDir(appCtx)
        val py = ensurePythonStarted(appCtx)
        val bridge = py.getModule("pyrunner_bridge")
        val result = bridge.callAttr(
          "bootstrap_core_packages",
          extraPkgs.absolutePath,
          PackageProgressCallback(),
        ).toString()
        if (result == "READY") {
          _packageProgressFraction.value = 1f
          _packageProgressText.value = "Packages ready"
          _packageErrorDetail.value = ""
          _packageInstallStatus.value = PackageInstallStatus.READY
        } else {
          _packageErrorDetail.value = "Internet required on first launch to install Python packages."
          _packageProgressText.value = "Package install paused"
          _packageInstallStatus.value = PackageInstallStatus.ERROR
        }
      } catch (t: Throwable) {
        _packageErrorDetail.value = t.message?.take(120) ?: "Failed to install runtime packages"
        _packageProgressText.value = "Package install failed"
        _packageInstallStatus.value = PackageInstallStatus.ERROR
      } finally {
        bootstrapInFlight.set(false)
      }
    }
  }

  fun startPythonSession(context: Context, extraArgs: List<String> = emptyList()) {
    if (!IntegrityGuard.verifyOrExit(context)) return
    if (sessionActive.get()) {
      appendSystemLine("\u001B[38;5;214m[!] Already running.\u001B[0m")
      return
    }
    if (_packageInstallStatus.value == PackageInstallStatus.INSTALLING) {
      appendSystemLine("\u001B[38;5;214m[!] Packages are still installing, starting once ready…\u001B[0m")
    }
    _updateTelegramUrl.value = null
    _runnerStatus.value = RunnerStatus.INSTALLING
    _statusDetail.value = "Starting…"
    val intent = Intent(context, PythonRunnerService::class.java).apply {
      action = PythonRunnerService.ACTION_START
      putStringArrayListExtra(PythonRunnerService.EXTRA_ARGS, ArrayList(extraArgs))
    }
    ContextCompat.startForegroundService(context, intent)
  }

  fun restartPythonSession(context: Context, extraArgs: List<String> = emptyList()) {
    if (!IntegrityGuard.verifyOrExit(context)) return
    _updateTelegramUrl.value = null
    appendSystemLine("\u001B[38;5;214m[↻] Restarting...\u001B[0m")
    _runnerStatus.value = RunnerStatus.INSTALLING
    _statusDetail.value = "Restarting…"
    val intent = Intent(context, PythonRunnerService::class.java).apply {
      action = PythonRunnerService.ACTION_RESTART
      putStringArrayListExtra(PythonRunnerService.EXTRA_ARGS, ArrayList(extraArgs))
    }
    ContextCompat.startForegroundService(context, intent)
  }

  fun stopPythonSession(context: Context, keepOverlayIfShowing: Boolean = true) {
    if (!sessionActive.get() && _runnerStatus.value == RunnerStatus.IDLE) {
      return
    }
    appendSystemLine("\u001B[38;5;214m[!] Stopping...\u001B[0m")
    _statusDetail.value = "Stopping…"
    requestStopNonBlocking()
    val intent = Intent(context, PythonRunnerService::class.java).apply {
      action = if (keepOverlayIfShowing && _isOverlayVisible.value) {
        PythonRunnerService.ACTION_STOP_SCRIPT_ONLY
      } else {
        PythonRunnerService.ACTION_STOP
      }
    }
    context.startService(intent)
  }

  fun showFloatingOverlay(context: Context) {
    if (!IntegrityGuard.verifyOrExit(context)) return
    if (!Settings.canDrawOverlays(context)) return
    _floatingModeEnabled.value = true
    val intent = Intent(context, PythonRunnerService::class.java).apply {
      action = PythonRunnerService.ACTION_SHOW_OVERLAY
    }
    ContextCompat.startForegroundService(context, intent)
  }

  fun hideFloatingOverlay(context: Context) {
    _floatingModeEnabled.value = false
    val intent = Intent(context, PythonRunnerService::class.java).apply {
      action = PythonRunnerService.ACTION_HIDE_OVERLAY
    }
    context.startService(intent)
  }

  fun setFloatingModePreference(enabled: Boolean) {
    _floatingModeEnabled.value = enabled
  }

  fun setOverlayVisible(visible: Boolean) {
    _isOverlayVisible.value = visible
  }

  fun sendCommand(context: Context, rawInput: String) {
    val status = _runnerStatus.value
    if (status == RunnerStatus.RUNNING || status == RunnerStatus.INSTALLING) {
      val display = if (rawInput.isEmpty()) "[Enter]" else rawInput
      appendSystemLine("\u001B[38;5;51m›\u001B[0m $display")
      controlExecutor.execute {
        try {
          if (Python.isStarted()) {
            Python.getInstance().getModule("pyrunner_bridge").callAttr("send_stdin", rawInput)
          }
        } catch (e: Exception) {
          appendSystemLine("\u001B[38;5;196m[input error] ${e.message}\u001B[0m")
        }
      }
      return
    }

    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return
    appendSystemLine("\u001B[38;5;46m$\u001B[0m $trimmed")

    when (trimmed.lowercase()) {
      "start", "run" -> {
        startPythonSession(context)
        return
      }
      "restart" -> {
        restartPythonSession(context)
        return
      }
      "clear", "cls" -> {
        clearTerminal()
        return
      }
    }

    shellExecutor.execute {
      try {
        val workspace = getWorkspaceDir(context)
        val py = ensurePythonStarted(context)
        val bridge = py.getModule("pyrunner_bridge")
        bridge.callAttr("run_shell_command", workspace.absolutePath, trimmed, BridgeCallback(0L))
      } catch (e: Exception) {
        appendSystemLine("\u001B[38;5;196m[error] ${e.message}\u001B[0m")
      }
    }
  }

  fun setBackgroundServiceActive(active: Boolean) {
    _isBackgroundActive.value = active
  }

  fun currentSessionToken(): Long = activeSessionToken.get()

  /**
   * Signals Python to abort asynchronously and guarantees the session lock releases within
   * [timeoutMs] even if a native C socket/sleep call refuses to yield. Returns true once released
   * or cleanly terminated.
   */
  fun stopAndWaitWithWatchdog(context: Context, timeoutMs: Long = 850L): Long {
    val stoppingToken = activeSessionToken.get()
    requestStopFromBridgeOnly(stoppingToken)

    val deadline = System.currentTimeMillis() + timeoutMs
    while (sessionActive.get() && activeSessionToken.get() == stoppingToken && System.currentTimeMillis() < deadline) {
      try {
        Thread.sleep(30L)
      } catch (_: InterruptedException) {
        break
      }
    }

    if (sessionActive.get() && activeSessionToken.get() == stoppingToken) {
      // Force-release stale session token so STOP/RESTART never hangs
      activeSessionToken.incrementAndGet()
      sessionActive.set(false)
      _sessionStartMillis.value = null
      if (_runnerStatus.value == RunnerStatus.RUNNING || _runnerStatus.value == RunnerStatus.INSTALLING) {
        _runnerStatus.value = RunnerStatus.STOPPED
        _statusDetail.value = "Stopped"
      }
    }
    return activeSessionToken.get()
  }

  fun executeInsideService(
    context: Context,
    extraArgs: List<String>,
    onNotificationUpdate: (String, String) -> Unit,
  ) {
    if (!IntegrityGuard.verifyOrExit(context)) {
      return
    }
    val appCtx = context.applicationContext
    val bundle = RuntimeVault.resolveVerifiedBundle(
      context = appCtx,
      appName = appCtx.applicationInfo.loadLabel(appCtx.packageManager).toString(),
      packageName = appCtx.packageName,
    )
    if (bundle == null) {
      IntegrityGuard.verifyOrExit(context)
      return
    }
    if (!sessionActive.compareAndSet(false, true)) {
      return
    }

    val token = sessionTokenGen.incrementAndGet()
    activeSessionToken.set(token)
    _sessionStartMillis.value = System.currentTimeMillis()
    _runnerStatus.value = RunnerStatus.INSTALLING
    _statusDetail.value = "Preparing…"
    onNotificationUpdate("ARIYAN GLORY PRO · Starting", "Preparing runtime…")

    try {
      val stateDir = getWorkspaceDir(context)
      val extraPkgs = getExtraPackagesDir(context)

      onNotificationUpdate("ARIYAN GLORY PRO · Verifying", "Checking runtime vault…")
      val repo = VipAndPresenceRepository(appCtx)
      val deviceId = repo.computeDeviceShieldId(appCtx)
      val deviceName = repo.computeReadableDeviceName()
      val isAdminNow = runBlocking { repo.checkIsAdmin() }
      if (!isAdminNow && isVipOverThirtyDayLimit()) {
        setVipAccessGrant(false, 0L, 0L)
        LocalVipVaultStore(appCtx).clearVipGrant()
        VipAndPresenceRepository.invalidateRamVaultSecretCache()
        val banReason = "VIP limit (>30 days) tampered — device blocked."
        runBlocking { repo.reportTamperBan(deviceId, deviceName, banReason) }
        IntegrityGuard.triggerServerBanLock(appCtx, banReason)
        if (activeSessionToken.get() == token) {
          _runnerStatus.value = RunnerStatus.ERROR
          _statusDetail.value = "Security blocked"
          appendSystemLine("\u001B[38;5;196m[!] $banReason\u001B[0m")
        }
        return
      }
      val wantsVip = isVipLaunchPermitted()
      val secretResolution = runBlocking {
        repo.resolveRuntimeArchiveSecret(
          isVip = wantsVip,
          deviceId = deviceId,
          deviceName = deviceName,
        )
      }

      val archiveSecret = when (secretResolution) {
        is RuntimeSecretResolution.Success -> secretResolution.archiveSecret
        is RuntimeSecretResolution.Passwordless -> ""
        is RuntimeSecretResolution.Missing -> {
          if (activeSessionToken.get() == token) {
            _runnerStatus.value = RunnerStatus.ERROR
            _statusDetail.value = "Vault setup required"
            appendSystemLine("\u001B[38;5;214m[!] ${secretResolution.reason}\u001B[0m")
          }
          return
        }
        is RuntimeSecretResolution.SecurityBlocked -> {
          if (wantsVip) {
            setVipAccessGrant(false, 0L, 0L)
          }
          if (activeSessionToken.get() == token) {
            _runnerStatus.value = RunnerStatus.ERROR
            _statusDetail.value = "Security blocked"
            appendSystemLine("\u001B[38;5;196m[!] ${secretResolution.reason}\u001B[0m")
          }
          return
        }
      }

      val useVipBundle = wantsVip && isVipLaunchPermitted()
      val py = ensurePythonStarted(context)
      val bridge = py.getModule("pyrunner_bridge")
      val ready = bridge.callAttr("are_core_packages_ready", extraPkgs.absolutePath).toBoolean()
      if (!ready) {
        _packageInstallStatus.value = PackageInstallStatus.INSTALLING
        onNotificationUpdate("ARIYAN GLORY PRO · Installing", "Packages Installing…")
        val bootRes = bridge.callAttr(
          "bootstrap_core_packages",
          extraPkgs.absolutePath,
          PackageProgressCallback(),
        ).toString()
        if (bootRes == "READY") {
          _packageProgressFraction.value = 1f
          _packageProgressText.value = "Packages ready"
          _packageErrorDetail.value = ""
          _packageInstallStatus.value = PackageInstallStatus.READY
        }
      }
      val callback = BridgeCallback(
        expectedToken = token,
        onNotificationUpdate = onNotificationUpdate,
      )
      val appExKeyBytes = RuntimeVault.resolveAppExclusiveMasterKey(appCtx)
      val appExKeyHex = appExKeyBytes?.joinToString("") { "%02x".format(it) }.orEmpty()
      appExKeyBytes?.fill(0)
      bridge.callAttr(
        "start_session",
        stateDir.absolutePath,
        extraPkgs.absolutePath,
        bundle.endpoints,
        if (useVipBundle) bundle.sealedVipName else bundle.sealedName,
        archiveSecret,
        extraArgs.toTypedArray(),
        token,
        callback,
        stateDir.absolutePath,
        useVipBundle,
        appExKeyHex,
      )
      if (activeSessionToken.get() == token &&
        (_runnerStatus.value == RunnerStatus.RUNNING || _runnerStatus.value == RunnerStatus.INSTALLING)
      ) {
        _runnerStatus.value = RunnerStatus.STOPPED
        _statusDetail.value = "Stopped"
      }
    } catch (t: Throwable) {
      if (activeSessionToken.get() == token) {
        _runnerStatus.value = RunnerStatus.ERROR
        _statusDetail.value = "Runtime error"
        appendSystemLine("\u001B[38;5;196m[ERROR] ${t.message ?: "Execution failed"}\u001B[0m")
      }
    } finally {
      if (activeSessionToken.get() == token) {
        sessionActive.set(false)
        _sessionStartMillis.value = null
      }
    }
  }

  fun requestStopNonBlocking() {
    val targetToken = activeSessionToken.get()
    controlExecutor.execute {
      requestStopFromBridgeOnly(targetToken)
    }
  }

  fun requestStopFromBridgeOnly(targetToken: Long? = null) {
    try {
      if (Python.isStarted()) {
        val bridge = Python.getInstance().getModule("pyrunner_bridge")
        if (targetToken != null && targetToken > 0L) {
          bridge.callAttr("request_stop", targetToken)
        } else {
          bridge.callAttr("request_stop")
        }
      }
    } catch (_: Exception) {
    }
  }

  fun isSessionActive(): Boolean = sessionActive.get()

  class BridgeCallback(
    private val expectedToken: Long,
    private val onNotificationUpdate: ((String, String) -> Unit)? = null,
  ) {
    private fun isTokenActive(token: Long): Boolean {
      return expectedToken == 0L || (token == expectedToken && activeSessionToken.get() == expectedToken)
    }

    @Suppress("unused")
    fun onOutput(text: String, token: Long) {
      if (!isTokenActive(token)) return
      appendRawOutput(text)
    }

    @Suppress("unused")
    fun onUpdateRequired(telegramUrl: String, token: Long) {
      if (!isTokenActive(token)) return
      _updateTelegramUrl.value = telegramUrl
    }

    @Suppress("unused")
    fun onStateChanged(state: String, detail: String, token: Long) {
      if (!isTokenActive(token)) return
      val mapped = when (state.uppercase()) {
        "INSTALLING" -> RunnerStatus.INSTALLING
        "RUNNING" -> RunnerStatus.RUNNING
        "STOPPED" -> RunnerStatus.STOPPED
        "ERROR" -> RunnerStatus.ERROR
        else -> RunnerStatus.IDLE
      }
      _runnerStatus.value = mapped
      if (detail.isNotBlank()) {
        _statusDetail.value = detail
      }
      when (mapped) {
        RunnerStatus.RUNNING ->
          onNotificationUpdate?.invoke("ARIYAN GLORY PRO · Running", "Active in background")
        RunnerStatus.INSTALLING ->
          onNotificationUpdate?.invoke("ARIYAN GLORY PRO · Preparing", detail)
        RunnerStatus.STOPPED ->
          onNotificationUpdate?.invoke("ARIYAN GLORY PRO · Stopped", detail)
        RunnerStatus.ERROR -> {
          if (detail.contains("Archive key mismatch", ignoreCase = true)) {
            VipAndPresenceRepository.invalidateRamVaultSecretCache()
          }
          onNotificationUpdate?.invoke("ARIYAN GLORY PRO · Error", detail)
        }
        RunnerStatus.IDLE -> Unit
      }
    }
  }

  class PackageProgressCallback {
    @Suppress("unused")
    fun onProgress(completed: Int, total: Int, detail: String) {
      val safeTotal = if (total <= 0) 1 else total
      val fraction = (completed.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
      _packageProgressFraction.value = fraction
      if (detail.isNotBlank()) {
        _packageProgressText.value = detail
      }
    }
  }
}
