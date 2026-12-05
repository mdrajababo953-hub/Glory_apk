package com.example.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.firebase.AdminLockoutRecord
import com.example.firebase.AdminLockoutStatus
import com.example.firebase.AdminOnlineLoginOutcome
import com.example.firebase.AdminVaultSecretsStatus
import com.example.firebase.AppUserRecord
import com.example.firebase.BlockedDeviceRecord
import com.example.firebase.GlobalAppConfigRecord
import com.example.firebase.LocalVipVaultStore
import com.example.firebase.TamperAlertRecord
import com.example.firebase.VercelAdminSecrets
import com.example.firebase.VipAccessState
import com.example.firebase.VipActivationFailure
import com.example.firebase.VipAndPresenceRepository
import com.example.firebase.VipFreePostRecord
import com.example.firebase.VipKeyRecord
import com.example.firebase.consumePendingGoogleAuthIfAny
import com.example.firebase.formatKeyDurationHours
import com.example.firebase.onGoogleAdminBrowserLoginClicked
import com.example.firebase.onGoogleAdminLoginClicked
import com.example.firebase.signOutFromFirebase
import com.example.network.VercelApiClient
import com.example.python.IntegrityGuard
import com.example.python.PackageInstallStatus
import com.example.python.PyLockCipher
import com.example.python.PythonRuntimeManager
import com.example.python.RunnerStatus
import com.example.python.TerminalLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PyLockPasswordMode {
  FREE_VAULT,
  VIP_VAULT,
  APP_EXCLUSIVE,
  CUSTOM,
}

data class PyLockToolState(
  val sourceFileName: String = "",
  val sourceContent: String = "",
  val sourceRawBytes: ByteArray = ByteArray(0),
  val sourceBytes: Int = 0,
  val isPythonFile: Boolean = false,
  val isAlreadyLockedFile: Boolean = false,
  val detectedLockFormat: String = "",
  val syntaxValid: Boolean = false,
  val syntaxMessage: String = "",
  val encryptedCode: String = "",
  val outputBytes: ByteArray = ByteArray(0),
  val isBinaryOutput: Boolean = false,
  val outputMimeType: String = "application/octet-stream",
  val outputFileName: String = "",
  val isProcessing: Boolean = false,
  val error: String? = null,
  val success: String? = null,
) {
  val hasOutput: Boolean
    get() = outputBytes.isNotEmpty() || encryptedCode.isNotEmpty()
}

data class PyRunnerUiState(
  val runnerStatus: RunnerStatus = RunnerStatus.IDLE,
  val statusDetail: String = "Ready",
  val terminalLines: List<TerminalLine> = emptyList(),
  val isBackgroundActive: Boolean = false,
  val isOverlayVisible: Boolean = false,
  val floatingModeEnabled: Boolean = true,
  val hasOverlayPermission: Boolean = false,
  val elapsedSeconds: Long = 0L,
  val commandInput: String = "",
  val updateTelegramUrl: String? = null,
  val packageInstallStatus: PackageInstallStatus = PackageInstallStatus.IDLE,
  val packageProgressText: String = "",
  val packageProgressFraction: Float = 0f,
  val packageErrorDetail: String = "",
  val vipState: VipAccessState = VipAccessState(),
  val vipErrorMessage: String? = null,
  val isVipSyncing: Boolean = false,
  val vipUnlockCelebrationKey: String? = null,
  val vipUnlockCelebrationDuration: String = "",
  val vipFreePost: VipFreePostRecord = VipFreePostRecord(),
  val adminKeys: List<VipKeyRecord> = emptyList(),
  val adminBlockedDevices: List<BlockedDeviceRecord> = emptyList(),
  val adminLockouts: List<AdminLockoutRecord> = emptyList(),
  val adminUsers: List<AppUserRecord> = emptyList(),
  val usersLastSyncedMs: Long = 0L,
  val adminLockoutStatus: AdminLockoutStatus = AdminLockoutStatus(),
  val isAdminSyncing: Boolean = false,
  val adminNotice: String? = null,
  val globalConfig: GlobalAppConfigRecord = GlobalAppConfigRecord(),
  val isAdminAuthInProgress: Boolean = false,
  val showAdminLoginDialog: Boolean = false,
  val showAdminDialog: Boolean = false,
  val showAuthCancelledDialog: Boolean = false,
  val authCancelledDiagnostic: String? = null,
  val nonAdminDeniedEmail: String? = null,
  val adminAuthError: String? = null,
  val adminOnlineLoginError: String? = null,
  val isAdminPasswordChanging: Boolean = false,
  val adminPasswordChangeError: String? = null,
  val adminPasswordChangeSuccess: String? = null,
  val vaultSecretsStatus: AdminVaultSecretsStatus = AdminVaultSecretsStatus(),
  val isVaultSecretsSaving: Boolean = false,
  val vaultSecretsError: String? = null,
  val vaultSecretsSuccess: String? = null,
  val currentSigningCertSha256: String = "",
  val permanentLockReason: String? = null,
  val pyLockToolState: PyLockToolState = PyLockToolState(),
  val adminTamperAlerts: List<TamperAlertRecord> = emptyList(),
  val vercelAdminSecrets: VercelAdminSecrets = VercelAdminSecrets(),
  val vercelVerifyInProgress: Boolean = false,
  val vercelVerifyMessage: String? = null,
  val vercelVerifyOk: Boolean? = null,
) {
  val isRunningOrInstalling: Boolean
    get() = runnerStatus == RunnerStatus.RUNNING || runnerStatus == RunnerStatus.INSTALLING
  val unreadTamperAlertCount: Int
    get() = adminTamperAlerts.count { !it.read }
}

class PyRunnerViewModel(
  private val app: Application,
  private val repo: VipAndPresenceRepository,
) : ViewModel() {

  private val deviceShieldId: String = repo.computeDeviceShieldId(app)
  private val deviceName: String = repo.computeReadableDeviceName()
  private val currentSigningCertSha256: String = IntegrityGuard.getSigningCertSha256(app)

  private val commandInputFlow = MutableStateFlow("")
  private val elapsedSecondsFlow = MutableStateFlow(0L)
  private val overlayPermissionFlow = MutableStateFlow(Settings.canDrawOverlays(app))
  private val vipStateFlow = MutableStateFlow(
    VipAccessState(
      deviceShieldId = deviceShieldId,
      deviceName = deviceName,
    ),
  )
  private val vipErrorFlow = MutableStateFlow<String?>(null)
  private val isVipSyncingFlow = MutableStateFlow(false)
  private val vipUnlockCelebrationKeyFlow = MutableStateFlow<String?>(null)
  private val vipUnlockCelebrationDurationFlow = MutableStateFlow("")
  private val vipFreePostFlow = MutableStateFlow(repo.loadCachedVipFreePost())
  private val adminKeysFlow = MutableStateFlow<List<VipKeyRecord>>(emptyList())
  private val adminBlockedDevicesFlow = MutableStateFlow<List<BlockedDeviceRecord>>(emptyList())
  private val adminLockoutsFlow = MutableStateFlow<List<AdminLockoutRecord>>(emptyList())
  private val adminUsersFlow = MutableStateFlow(repo.loadCachedAdminUsers())
  private val usersLastSyncedMsFlow = MutableStateFlow(repo.getAdminUsersCachedAtMs())
  private val adminLockoutStatusFlow = MutableStateFlow(repo.getLocalAdminLockoutStatus())
  private val isAdminSyncingFlow = MutableStateFlow(false)
  private val adminNoticeFlow = MutableStateFlow<String?>(null)
  private val globalConfigFlow = MutableStateFlow(repo.loadCachedGlobalConfig())
  private val dismissedServerUpdateUrlFlow = MutableStateFlow<String?>(null)
  @Volatile private var lastForegroundSyncMs: Long = 0L

  private val isAdminAuthInProgressFlow = MutableStateFlow(false)
  private val showAdminLoginDialogFlow = MutableStateFlow(false)
  private val showAdminDialogFlow = MutableStateFlow(false)
  private val showAuthCancelledDialogFlow = MutableStateFlow(false)
  private val authCancelledDiagnosticFlow = MutableStateFlow<String?>(null)
  private val nonAdminDeniedEmailFlow = MutableStateFlow<String?>(null)
  private val adminAuthErrorFlow = MutableStateFlow<String?>(null)
  private val adminOnlineLoginErrorFlow = MutableStateFlow<String?>(null)
  private val isAdminPasswordChangingFlow = MutableStateFlow(false)
  private val adminPasswordChangeErrorFlow = MutableStateFlow<String?>(null)
  private val adminPasswordChangeSuccessFlow = MutableStateFlow<String?>(null)
  private val vaultSecretsStatusFlow = MutableStateFlow(AdminVaultSecretsStatus())
  private val isVaultSecretsSavingFlow = MutableStateFlow(false)
  private val vaultSecretsErrorFlow = MutableStateFlow<String?>(null)
  private val vaultSecretsSuccessFlow = MutableStateFlow<String?>(null)
  private val pyLockToolFlow = MutableStateFlow(PyLockToolState())
  private val adminTamperAlertsFlow = MutableStateFlow<List<TamperAlertRecord>>(emptyList())
  private val vercelAdminSecretsFlow = MutableStateFlow(VercelAdminSecrets())
  private val vercelVerifyInProgressFlow = MutableStateFlow(false)
  private val vercelVerifyMessageFlow = MutableStateFlow<String?>(null)
  private val vercelVerifyOkFlow = MutableStateFlow<Boolean?>(null)
  private val notifiedTamperAlertIds = HashSet<String>()

  private val baseRunnerFlow = combine(
    PythonRuntimeManager.runnerStatus,
    PythonRuntimeManager.statusDetail,
    PythonRuntimeManager.terminalLines,
    PythonRuntimeManager.isBackgroundActive,
    PythonRuntimeManager.isOverlayVisible,
  ) { status, detail, lines, bgActive, overlayVis ->
    BaseRunnerSnapshot(
      runnerStatus = status,
      statusDetail = detail,
      terminalLines = lines,
      isBackgroundActive = bgActive,
      isOverlayVisible = overlayVis,
    )
  }

  private val packageBootstrapFlow = combine(
    PythonRuntimeManager.packageInstallStatus,
    PythonRuntimeManager.packageProgressText,
    PythonRuntimeManager.packageProgressFraction,
    PythonRuntimeManager.packageErrorDetail,
  ) { status, text, fraction, errDetail ->
    PackageBootstrapSnapshot(
      status = status,
      progressText = text,
      progressFraction = fraction,
      errorDetail = errDetail,
    )
  }

  private val vipPortalUiFlow = combine(
    vipStateFlow,
    vipErrorFlow,
    isVipSyncingFlow,
    vipUnlockCelebrationKeyFlow,
    vipUnlockCelebrationDurationFlow,
  ) { vipState, vipError, isSyncing, celKey, celDuration ->
    VipPortalUiSnapshot(
      vipState = vipState,
      vipErrorMessage = vipError,
      isVipSyncing = isSyncing,
      celebrationKey = celKey,
      celebrationDuration = celDuration,
    )
  }

  private val adminConfigSnapshotFlow = combine(
    globalConfigFlow,
    vipFreePostFlow,
    adminBlockedDevicesFlow,
    adminLockoutsFlow,
    isAdminPasswordChangingFlow,
    adminPasswordChangeErrorFlow,
    adminPasswordChangeSuccessFlow,
    isAdminSyncingFlow,
  ) { values ->
    @Suppress("UNCHECKED_CAST")
    AdminConfigSnapshot(
      globalConfig = values[0] as GlobalAppConfigRecord,
      vipFreePost = values[1] as VipFreePostRecord,
      adminBlockedDevices = values[2] as List<BlockedDeviceRecord>,
      adminLockouts = values[3] as List<AdminLockoutRecord>,
      isAdminPasswordChanging = values[4] as Boolean,
      adminPasswordChangeError = values[5] as String?,
      adminPasswordChangeSuccess = values[6] as String?,
      isAdminSyncing = values[7] as Boolean,
    )
  }

  private val adminUsersDirSnapshotFlow = combine(
    adminUsersFlow,
    usersLastSyncedMsFlow,
  ) { users, cachedAt ->
    users to cachedAt
  }

  private val authUiFlow = combine<Any?, AdminAuthUiSnapshot>(
    isAdminAuthInProgressFlow,
    showAdminLoginDialogFlow,
    showAdminDialogFlow,
    showAuthCancelledDialogFlow,
    authCancelledDiagnosticFlow,
    nonAdminDeniedEmailFlow,
    adminAuthErrorFlow,
    adminOnlineLoginErrorFlow,
    adminLockoutStatusFlow,
  ) { values ->
    AdminAuthUiSnapshot(
      isAdminAuthInProgress = values[0] as Boolean,
      showAdminLoginDialog = values[1] as Boolean,
      showAdminDialog = values[2] as Boolean,
      showAuthCancelledDialog = values[3] as Boolean,
      authCancelledDiagnostic = values[4] as String?,
      nonAdminDeniedEmail = values[5] as String?,
      adminAuthError = values[6] as String?,
      adminOnlineLoginError = values[7] as String?,
      adminLockoutStatus = values[8] as AdminLockoutStatus,
    )
  }

  private val vaultSecretsUiFlow = combine(
    vaultSecretsStatusFlow,
    isVaultSecretsSavingFlow,
    vaultSecretsErrorFlow,
    vaultSecretsSuccessFlow,
  ) { status, isSaving, err, success ->
    VaultSecretsUiSnapshot(
      status = status,
      isSaving = isSaving,
      error = err,
      success = success,
    )
  }

  private val vercelUiFlow = combine(
    adminTamperAlertsFlow,
    vercelAdminSecretsFlow,
    vercelVerifyInProgressFlow,
    vercelVerifyMessageFlow,
    vercelVerifyOkFlow,
  ) { alerts, secrets, verifying, msg, ok ->
    VercelAdminUiSnapshot(
      tamperAlerts = alerts,
      secrets = secrets,
      verifyInProgress = verifying,
      verifyMessage = msg,
      verifyOk = ok,
    )
  }

  private val firebaseMetaFlow = combine(
    vipPortalUiFlow,
    adminKeysFlow,
    adminNoticeFlow,
    adminConfigSnapshotFlow,
    authUiFlow,
    adminUsersDirSnapshotFlow,
    vaultSecretsUiFlow,
    vercelUiFlow,
  ) { values ->
    @Suppress("UNCHECKED_CAST")
    val usersPair = values[5] as Pair<List<AppUserRecord>, Long>
    FirebaseMetaSnapshot(
      vipPortal = values[0] as VipPortalUiSnapshot,
      adminKeys = values[1] as List<VipKeyRecord>,
      adminNotice = values[2] as String?,
      configSnapshot = values[3] as AdminConfigSnapshot,
      authUi = values[4] as AdminAuthUiSnapshot,
      adminUsers = usersPair.first,
      usersLastSyncedMs = usersPair.second,
      vaultUi = values[6] as VaultSecretsUiSnapshot,
      vercelUi = values[7] as VercelAdminUiSnapshot,
    )
  }

  val uiState: StateFlow<PyRunnerUiState> =
    combine(
      baseRunnerFlow,
      packageBootstrapFlow,
      PythonRuntimeManager.floatingModeEnabled,
      overlayPermissionFlow,
      elapsedSecondsFlow,
      commandInputFlow,
      PythonRuntimeManager.updateTelegramUrl,
      firebaseMetaFlow,
      dismissedServerUpdateUrlFlow,
      IntegrityGuard.permanentLockReason,
      pyLockToolFlow,
    ) { values ->
      val base = values[0] as BaseRunnerSnapshot
      val pkg = values[1] as PackageBootstrapSnapshot
      val floatEnabled = values[2] as Boolean
      val hasPerm = values[3] as Boolean
      val elapsed = values[4] as Long
      val input = values[5] as String
      val localUpdateUrl = values[6] as String?
      val meta = values[7] as FirebaseMetaSnapshot
      val dismissedServerUrl = values[8] as String?
      val permLockReason = values[9] as String?
      val pyLockState = values[10] as PyLockToolState
      val cfg = meta.configSnapshot.globalConfig
      val serverUpdateUrl = cfg.forceUpdateUrl
        .takeIf {
          it.isNotBlank() &&
            !meta.vipPortal.vipState.isAdmin &&
            (!cfg.allowDismissUpdate || it != dismissedServerUrl)
        }
      val effectiveUpdateUrl = localUpdateUrl?.takeIf { it.isNotBlank() } ?: serverUpdateUrl
      PyRunnerUiState(
        runnerStatus = base.runnerStatus,
        statusDetail = base.statusDetail,
        terminalLines = base.terminalLines,
        isBackgroundActive = base.isBackgroundActive,
        isOverlayVisible = base.isOverlayVisible,
        floatingModeEnabled = floatEnabled,
        hasOverlayPermission = hasPerm,
        elapsedSeconds = elapsed,
        commandInput = input,
        updateTelegramUrl = effectiveUpdateUrl,
        packageInstallStatus = pkg.status,
        packageProgressText = pkg.progressText,
        packageProgressFraction = pkg.progressFraction,
        packageErrorDetail = pkg.errorDetail,
        vipState = meta.vipPortal.vipState,
        vipErrorMessage = meta.vipPortal.vipErrorMessage,
        isVipSyncing = meta.vipPortal.isVipSyncing,
        vipUnlockCelebrationKey = meta.vipPortal.celebrationKey,
        vipUnlockCelebrationDuration = meta.vipPortal.celebrationDuration,
        vipFreePost = meta.configSnapshot.vipFreePost,
        adminKeys = meta.adminKeys,
        adminBlockedDevices = meta.configSnapshot.adminBlockedDevices,
        adminLockouts = meta.configSnapshot.adminLockouts,
        adminUsers = meta.adminUsers,
        usersLastSyncedMs = meta.usersLastSyncedMs,
        adminLockoutStatus = meta.authUi.adminLockoutStatus,
        isAdminSyncing = meta.configSnapshot.isAdminSyncing,
        adminNotice = meta.adminNotice,
        globalConfig = meta.configSnapshot.globalConfig,
        isAdminAuthInProgress = meta.authUi.isAdminAuthInProgress,
        showAdminLoginDialog = meta.authUi.showAdminLoginDialog,
        showAdminDialog = meta.authUi.showAdminDialog,
        showAuthCancelledDialog = meta.authUi.showAuthCancelledDialog,
        authCancelledDiagnostic = meta.authUi.authCancelledDiagnostic,
        nonAdminDeniedEmail = meta.authUi.nonAdminDeniedEmail,
        adminAuthError = meta.authUi.adminAuthError,
        adminOnlineLoginError = meta.authUi.adminOnlineLoginError,
        isAdminPasswordChanging = meta.configSnapshot.isAdminPasswordChanging,
        adminPasswordChangeError = meta.configSnapshot.adminPasswordChangeError,
        adminPasswordChangeSuccess = meta.configSnapshot.adminPasswordChangeSuccess,
        vaultSecretsStatus = meta.vaultUi.status,
        isVaultSecretsSaving = meta.vaultUi.isSaving,
        vaultSecretsError = meta.vaultUi.error,
        vaultSecretsSuccess = meta.vaultUi.success,
        currentSigningCertSha256 = currentSigningCertSha256,
        permanentLockReason = permLockReason,
        pyLockToolState = pyLockState,
        adminTamperAlerts = meta.vercelUi.tamperAlerts,
        vercelAdminSecrets = meta.vercelUi.secrets,
        vercelVerifyInProgress = meta.vercelUi.verifyInProgress,
        vercelVerifyMessage = meta.vercelUi.verifyMessage,
        vercelVerifyOk = meta.vercelUi.verifyOk,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = PyRunnerUiState(
        hasOverlayPermission = Settings.canDrawOverlays(app),
        vipState = repo.loadCurrentLocalVipAccess(deviceShieldId, deviceName),
        vipFreePost = repo.loadCachedVipFreePost(),
        globalConfig = repo.loadCachedGlobalConfig(),
        adminLockoutStatus = repo.getLocalAdminLockoutStatus(),
        currentSigningCertSha256 = currentSigningCertSha256,
        permanentLockReason = IntegrityGuard.permanentLockReason.value,
      ),
    )

  init {
    val integrityOk = IntegrityGuard.verifyOrExit(app)
    applyTerminalBufferConfig(globalConfigFlow.value)
    val initialLocalVip = repo.loadCurrentLocalVipAccess(deviceShieldId, deviceName)
    applyVerifiedVipState(initialLocalVip)
    viewModelScope.launch {
      repo.flushPendingTamperReports(deviceShieldId, deviceName)
    }
    if (integrityOk) {
      PythonRuntimeManager.bootstrapRuntimePackagesIfNeeded(app)
      startElapsedAndVipCountdownTicker()
      refreshInitialStartupState()
    }
  }

  fun retryPackageBootstrap() {
    PythonRuntimeManager.bootstrapRuntimePackagesIfNeeded(app, forceRetry = true)
  }

  fun dismissVipUnlockCelebration() {
    vipUnlockCelebrationKeyFlow.value = null
    vipUnlockCelebrationDurationFlow.value = ""
  }

  private fun applyTerminalBufferConfig(cfg: GlobalAppConfigRecord) {
    PythonRuntimeManager.setTerminalMaxLines(cfg.maxTerminalLines)
    PythonRuntimeManager.setTerminalAutoClear(cfg.autoClearTopLogs)
  }

  private suspend fun syncBlockedDeviceState(isAdmin: Boolean, force: Boolean) {
    val blockedRec = repo.checkBlockedDeviceRecordOnce(deviceShieldId, force = force)
    val rawBlocked = blockedRec?.blocked == true
    val blockReason = blockedRec?.reason.orEmpty()
    val blockedNow = rawBlocked && !isAdmin
    if (blockedNow) {
      repo.clearLocalVipGrant()
      PythonRuntimeManager.setVipAccessGrant(false, 0L, 0L)
      vipStateFlow.update {
        it.copy(
          vipActive = false,
          activeKey = "",
          expiresAtServerMs = 0L,
          remainingSeconds = 0L,
          totalDurationSeconds = 0L,
          isBlocked = true,
          blockReason = blockReason,
        )
      }
      if (PythonRuntimeManager.isSessionActive()) {
        PythonRuntimeManager.stopPythonSession(app, keepOverlayIfShowing = false)
      }
      if (blockedRec?.source == "TAMPER_SHIELD") {
        IntegrityGuard.triggerServerBanLock(
          context = app,
          reason = blockReason.ifBlank { "Device permanently banned due to app tampering." },
        )
      }
    } else {
      if (!isAdmin && IntegrityGuard.isServerSyncedLockOnly(app)) {
        IntegrityGuard.clearServerSyncedLockOnUnblock(app)
      }
      if (vipStateFlow.value.isBlocked) {
        vipStateFlow.update { it.copy(isBlocked = false, blockReason = "") }
      }
    }
  }

  private fun refreshInitialStartupState() {
    viewModelScope.launch {
      val isGoogleAdmin = repo.checkIsGoogleAdmin()
      val isOnlineAdmin = if (!isGoogleAdmin && repo.currentOnlineSession() != null) {
        repo.verifyOnlineAdminSessionValid()
      } else {
        false
      }
      val isAdmin = isGoogleAdmin || isOnlineAdmin

      val localVip = repo.loadCurrentLocalVipAccess(
        deviceId = deviceShieldId,
        deviceName = deviceName,
        isAdminKnown = isAdmin,
        isGoogleAdminKnown = isGoogleAdmin,
      )
      applyVerifiedVipState(localVip)

      // Fetch config & post adhering to TTLs, and force server ban check so clean APK reinstalls never bypass a ban
      val cfg = repo.fetchGlobalConfigOnce(force = false)
      globalConfigFlow.value = cfg
      applyTerminalBufferConfig(cfg)

      val post = repo.fetchVipFreePostOnce(force = false)
      vipFreePostFlow.value = post

      syncBlockedDeviceState(isAdmin = isAdmin, force = true)

      lastForegroundSyncMs = System.currentTimeMillis()
      repo.registerUserCheckInIfNeeded(
        deviceId = deviceShieldId,
        deviceName = deviceName,
        appVersion = BuildConfig.VERSION_NAME,
        vipActive = vipStateFlow.value.vipActive,
      )
      if (isAdmin) {
        val alerts = repo.fetchAdminTamperAlertsOnce(isGoogleAdmin)
        adminTamperAlertsFlow.value = alerts
        maybeNotifyAdminOfUnreadTamperAlerts(alerts)
      }
    }
  }

  fun onAppForegrounded() {
    viewModelScope.launch {
      repo.flushPendingTamperReports(deviceShieldId, deviceName)
      val isAdmin = vipStateFlow.value.isAdmin
      syncBlockedDeviceState(isAdmin = isAdmin, force = IntegrityGuard.isServerSyncedLockOnly(app))
    }
    if (!IntegrityGuard.verifyOrExit(app)) return
    val nowMs = System.currentTimeMillis()
    if (nowMs - lastForegroundSyncMs < LocalVipVaultStore.CONFIG_TTL_MS) return
    lastForegroundSyncMs = nowMs
    viewModelScope.launch {
      val cfg = repo.fetchGlobalConfigOnce(force = false)
      globalConfigFlow.value = cfg
      applyTerminalBufferConfig(cfg)

      val post = repo.fetchVipFreePostOnce(force = false)
      vipFreePostFlow.value = post

      val isAdmin = vipStateFlow.value.isAdmin
      syncBlockedDeviceState(isAdmin = isAdmin, force = false)

      repo.registerUserCheckInIfNeeded(
        deviceId = deviceShieldId,
        deviceName = deviceName,
        appVersion = BuildConfig.VERSION_NAME,
        vipActive = vipStateFlow.value.vipActive,
      )
    }
  }

  private fun syncAdminLockoutFromServer() {
    viewModelScope.launch {
      adminLockoutStatusFlow.value = repo.syncAndCheckAdminLockoutStatus(deviceShieldId)
    }
  }

  private fun startElapsedAndVipCountdownTicker() {
    viewModelScope.launch {
      while (isActive) {
        val startedAt = PythonRuntimeManager.sessionStartMillis.value
        elapsedSecondsFlow.value =
          if (startedAt != null) ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(0L)
          else 0L

        val curVip = vipStateFlow.value
        if (curVip.vipActive && curVip.expiresAtServerMs > 0L) {
          val wallEstimate = System.currentTimeMillis() + curVip.serverClockOffsetMs
          val monotonicEstimate = if (
            curVip.anchorServerMs > 0L &&
            curVip.anchorElapsedMs > 0L &&
            SystemClock.elapsedRealtime() >= curVip.anchorElapsedMs
          ) {
            curVip.anchorServerMs + (SystemClock.elapsedRealtime() - curVip.anchorElapsedMs)
          } else {
            0L
          }
          val effectiveNow = maxOf(wallEstimate, monotonicEstimate)
          val maxRemSec = LocalVipVaultStore.MAX_VIP_HOURS * 3600L + 120L
          val rem = ((curVip.expiresAtServerMs - effectiveNow) / 1000L).coerceAtLeast(0L)
          if (rem > maxRemSec && !curVip.isAdmin) {
            revokeLocalVipState()
            val banReason = "VIP countdown exceeded 30-day (720h) maximum limit."
            VipAndPresenceRepository.reportTamperBanAsync(app, banReason)
            IntegrityGuard.triggerServerBanLock(app, banReason)
          } else if (rem <= 0L || rem > maxRemSec) {
            revokeLocalVipState()
          } else if (rem != curVip.remainingSeconds) {
            vipStateFlow.update { it.copy(remainingSeconds = rem) }
          }
        }
        delay(1_000L)
      }
    }
  }

  fun onVipDialogOpened() {
    viewModelScope.launch {
      val post = repo.fetchVipFreePostOnce(force = false)
      vipFreePostFlow.value = post
      val cfg = repo.fetchGlobalConfigOnce(force = false)
      globalConfigFlow.value = cfg
      applyTerminalBufferConfig(cfg)
    }
  }

  fun refreshVipPortalStatus() {
    if (isVipSyncingFlow.value) return
    isVipSyncingFlow.value = true
    vipErrorFlow.value = null
    viewModelScope.launch {
      try {
        val cfg = repo.fetchGlobalConfigOnce(force = true)
        globalConfigFlow.value = cfg
        applyTerminalBufferConfig(cfg)

        val post = repo.fetchVipFreePostOnce(force = true)
        vipFreePostFlow.value = post

        if (vipStateFlow.value.vipActive) {
          repo.verifyVipAccessOnlineOnce(deviceShieldId, deviceName).onSuccess { verified ->
            applyVerifiedVipState(verified)
          }.onFailure { err ->
            vipErrorFlow.value = err.localizedMessage ?: "Failed to sync VIP status."
          }
        } else {
          val (rawBlocked, blockReason) = repo.checkBlockedStatusOnce(deviceShieldId, force = true)
          val blockedNow = rawBlocked && !vipStateFlow.value.isAdmin
          vipStateFlow.update {
            it.copy(
              isBlocked = blockedNow,
              blockReason = if (blockedNow) blockReason else "",
            )
          }
        }
      } finally {
        isVipSyncingFlow.value = false
      }
    }
  }

  private fun applyVerifiedVipState(verified: VipAccessState) {
    vipStateFlow.value = verified
    PythonRuntimeManager.setVipAccessGrant(
      active = verified.vipActive,
      expiresAtServerMs = verified.expiresAtServerMs,
      serverClockOffsetMs = verified.serverClockOffsetMs,
      anchorServerMs = verified.anchorServerMs,
      anchorElapsedMs = if (verified.anchorElapsedMs > 0L) verified.anchorElapsedMs else SystemClock.elapsedRealtime(),
    )
  }

  private fun revokeLocalVipState() {
    repo.clearLocalVipGrant()
    PythonRuntimeManager.setVipAccessGrant(false, 0L, 0L)
    vipStateFlow.update {
      it.copy(
        vipActive = false,
        activeKey = "",
        expiresAtServerMs = 0L,
        remainingSeconds = 0L,
        totalDurationSeconds = 0L,
      )
    }
  }

  private fun revokeOnlineAdminStateDueToSessionExpiry() {
    clearAdminLists()
    showAdminDialogFlow.value = false
    vipStateFlow.update { it.copy(isAdmin = false, adminEmail = "") }
    adminOnlineLoginErrorFlow.value =
      "Firebase Admin password changed or session expired. Please sign in again."
  }

  private fun clearAdminLists() {
    adminKeysFlow.value = emptyList()
    adminBlockedDevicesFlow.value = emptyList()
    adminLockoutsFlow.value = emptyList()
    adminTamperAlertsFlow.value = emptyList()
    vercelAdminSecretsFlow.value = VercelAdminSecrets()
    vercelVerifyMessageFlow.value = null
    vercelVerifyOkFlow.value = null
    vaultSecretsStatusFlow.value = AdminVaultSecretsStatus()
    vaultSecretsErrorFlow.value = null
    vaultSecretsSuccessFlow.value = null
  }

  fun refreshAdminDashboardData(showNotice: Boolean = false) {
    if (!vipStateFlow.value.isAdmin) return
    if (isAdminSyncingFlow.value && !showNotice) return
    isAdminSyncingFlow.value = true
    viewModelScope.launch {
      try {
        if (!repo.checkIsGoogleAdmin()) {
          val valid = repo.verifyOnlineAdminSessionValid()
          if (!valid) {
            revokeOnlineAdminStateDueToSessionExpiry()
            return@launch
          }
        }
        val cfg = repo.fetchGlobalConfigOnce(force = true)
        globalConfigFlow.value = cfg
        applyTerminalBufferConfig(cfg)

        val post = repo.fetchVipFreePostOnce(force = true)
        vipFreePostFlow.value = post

        repo.fetchAdminDashboardData(forceUsers = false).onSuccess { snap ->
          adminKeysFlow.value = snap.keys
          adminBlockedDevicesFlow.value = snap.blockedDevices
          adminLockoutsFlow.value = snap.lockouts
          adminTamperAlertsFlow.value = snap.tamperAlerts
          adminUsersFlow.value = snap.users
          usersLastSyncedMsFlow.value = snap.usersCachedAtMs
          maybeNotifyAdminOfUnreadTamperAlerts(snap.tamperAlerts)
          if (showNotice) {
            val lockedCount = snap.lockouts.count { it.locked }
            val unreadAlerts = snap.tamperAlerts.count { !it.read }
            adminNoticeFlow.value =
              "Synced ${snap.keys.size} keys, ${snap.users.size} users, ${snap.blockedDevices.size} blocked, $lockedCount lockouts, $unreadAlerts tamper alerts."
          }
        }.onFailure { err ->
          if (showNotice) {
            adminNoticeFlow.value = err.localizedMessage ?: "Failed to sync Admin data."
          }
        }

        repo.loadAdminRuntimeVaultSecrets().onSuccess { vaultStatus ->
          vaultSecretsStatusFlow.value = vaultStatus
        }
        vercelAdminSecretsFlow.value = repo.loadVercelAdminSecrets()
      } finally {
        isAdminSyncingFlow.value = false
      }
    }
  }

  fun adminForceSyncUsers() {
    if (!vipStateFlow.value.isAdmin || isAdminSyncingFlow.value) return
    isAdminSyncingFlow.value = true
    viewModelScope.launch {
      try {
        val (users, cachedAt) = repo.fetchAdminUsersDirectoryOnce(force = true)
        adminUsersFlow.value = users
        usersLastSyncedMsFlow.value = cachedAt
        adminNoticeFlow.value = "Synced ${users.size} users in 1 query (cached for 2.5h)."
      } catch (e: Exception) {
        adminNoticeFlow.value = e.localizedMessage ?: "Failed to sync users directory."
      } finally {
        isAdminSyncingFlow.value = false
      }
    }
  }

  fun onHeaderLoginClicked() {
    if (vipStateFlow.value.isAdmin) {
      openAdminDialog()
      return
    }
    adminOnlineLoginErrorFlow.value = null
    showAdminLoginDialogFlow.value = true
    syncAdminLockoutFromServer()
  }

  fun dismissAdminLoginDialog() {
    if (!isAdminAuthInProgressFlow.value) {
      showAdminLoginDialogFlow.value = false
      adminOnlineLoginErrorFlow.value = null
    }
  }

  fun clearAdminOnlineLoginError() {
    adminOnlineLoginErrorFlow.value = null
  }

  fun loginAdminWithOnlineCredentials(rawEmail: String, rawPassword: String) {
    if (!IntegrityGuard.verifyOrExit(app)) return
    if (adminLockoutStatusFlow.value.locked) {
      adminOnlineLoginErrorFlow.value =
        "This device is permanently blocked from Admin Panel login after 5 failed attempts."
      return
    }
    val cleanEmail = rawEmail.trim()
    if (cleanEmail.isEmpty()) {
      adminOnlineLoginErrorFlow.value = "Please enter the Admin Gmail address."
      return
    }
    if (rawPassword.isEmpty()) {
      adminOnlineLoginErrorFlow.value = "Please enter the Firebase online password."
      return
    }
    if (isAdminAuthInProgressFlow.value) return

    adminOnlineLoginErrorFlow.value = null
    isAdminAuthInProgressFlow.value = true

    viewModelScope.launch {
      when (
        val outcome = repo.signInAdminWithOnlineCredentials(
          rawEmail = cleanEmail,
          rawPassword = rawPassword,
          deviceId = deviceShieldId,
          deviceName = deviceName,
        )
      ) {
        is AdminOnlineLoginOutcome.Success -> {
          adminLockoutStatusFlow.value = AdminLockoutStatus()
          adminOnlineLoginErrorFlow.value = null
          showAdminLoginDialogFlow.value = false
          handleAdminSignedIn(email = outcome.session.adminEmail, isGoogle = false)
        }
        is AdminOnlineLoginOutcome.NotAdminEmail -> {
          isAdminAuthInProgressFlow.value = false
          adminLockoutStatusFlow.value = AdminLockoutStatus(
            failedAttempts = outcome.attempts,
            locked = outcome.locked,
            reason = "Unauthorized Admin email attempt",
          )
          if (outcome.locked) {
            adminOnlineLoginErrorFlow.value =
              "Device permanently blocked from Admin login after 5 failed attempts."
          } else {
            showAdminLoginDialogFlow.value = false
            nonAdminDeniedEmailFlow.value = outcome.email.ifBlank { "Public Gmail" }
          }
        }
        is AdminOnlineLoginOutcome.WrongPassword -> {
          isAdminAuthInProgressFlow.value = false
          adminLockoutStatusFlow.value = AdminLockoutStatus(
            failedAttempts = outcome.attempts,
            locked = outcome.locked,
            reason = outcome.message,
          )
          adminOnlineLoginErrorFlow.value = outcome.message
        }
        is AdminOnlineLoginOutcome.DeviceLocked -> {
          isAdminAuthInProgressFlow.value = false
          adminLockoutStatusFlow.value = AdminLockoutStatus(
            failedAttempts = outcome.attempts,
            locked = true,
            reason = outcome.message,
          )
          adminOnlineLoginErrorFlow.value = outcome.message
        }
        is AdminOnlineLoginOutcome.NetworkOrConfigError -> {
          isAdminAuthInProgressFlow.value = false
          adminOnlineLoginErrorFlow.value = outcome.message
        }
      }
    }
  }

  fun onGoogleAdminLoginClicked(
    activityContext: Context,
    credentialManager: CredentialManager,
  ) {
    if (vipStateFlow.value.isAdmin) {
      showAdminLoginDialogFlow.value = false
      openAdminDialog()
      return
    }
    if (isAdminAuthInProgressFlow.value) return
    showAuthCancelledDialogFlow.value = false
    authCancelledDiagnosticFlow.value = null
    adminAuthErrorFlow.value = null
    nonAdminDeniedEmailFlow.value = null
    isAdminAuthInProgressFlow.value = true

    viewModelScope.launch {
      val lock = repo.syncAndCheckAdminLockoutStatus(deviceShieldId)
      adminLockoutStatusFlow.value = lock
      if (lock.locked) {
        isAdminAuthInProgressFlow.value = false
        adminOnlineLoginErrorFlow.value =
          "This device is permanently blocked from Admin login after 5 failed attempts."
        return@launch
      }

      onGoogleAdminLoginClicked(
        context = activityContext,
        credentialManager = credentialManager,
        repo = repo,
        scope = viewModelScope,
        onAdminAuthSuccess = { email ->
          showAdminLoginDialogFlow.value = false
          handleAdminSignedIn(email = email, isGoogle = true)
        },
        onNotAdmin = { attemptedEmail ->
          isAdminAuthInProgressFlow.value = false
          showAuthCancelledDialogFlow.value = false
          viewModelScope.launch {
            val nextLock = repo.recordFailedAdminLoginAttempt(
              deviceId = deviceShieldId,
              deviceName = deviceName,
              reason = "Unauthorized Google account: $attemptedEmail",
            )
            adminLockoutStatusFlow.value = nextLock
            if (nextLock.locked) {
              adminOnlineLoginErrorFlow.value =
                "Device permanently blocked from Admin login after 5 failed attempts."
            } else {
              showAdminLoginDialogFlow.value = false
              nonAdminDeniedEmailFlow.value = attemptedEmail.ifBlank { "Public Gmail" }
            }
          }
        },
        onAuthError = { msg ->
          isAdminAuthInProgressFlow.value = false
          showAuthCancelledDialogFlow.value = false
          adminAuthErrorFlow.value = msg
        },
        onAuthCancelled = { diag ->
          isAdminAuthInProgressFlow.value = false
          authCancelledDiagnosticFlow.value = diag
          showAuthCancelledDialogFlow.value = true
        },
      )
    }
  }

  fun onBrowserAdminLoginClicked(activityContext: Context) {
    if (vipStateFlow.value.isAdmin) {
      showAdminLoginDialogFlow.value = false
      openAdminDialog()
      return
    }
    val activity = activityContext as? Activity
    if (activity == null) {
      adminAuthErrorFlow.value = "Activity context unavailable for browser login."
      return
    }
    if (isAdminAuthInProgressFlow.value) return
    showAuthCancelledDialogFlow.value = false
    authCancelledDiagnosticFlow.value = null
    adminAuthErrorFlow.value = null
    nonAdminDeniedEmailFlow.value = null
    isAdminAuthInProgressFlow.value = true

    viewModelScope.launch {
      val lock = repo.syncAndCheckAdminLockoutStatus(deviceShieldId)
      adminLockoutStatusFlow.value = lock
      if (lock.locked) {
        isAdminAuthInProgressFlow.value = false
        adminOnlineLoginErrorFlow.value =
          "This device is permanently blocked from Admin login after 5 failed attempts."
        return@launch
      }

      onGoogleAdminBrowserLoginClicked(
        activity = activity,
        repo = repo,
        scope = viewModelScope,
        onAdminAuthSuccess = { email ->
          showAdminLoginDialogFlow.value = false
          handleAdminSignedIn(email = email, isGoogle = true)
        },
        onNotAdmin = { attemptedEmail ->
          isAdminAuthInProgressFlow.value = false
          showAuthCancelledDialogFlow.value = false
          viewModelScope.launch {
            val nextLock = repo.recordFailedAdminLoginAttempt(
              deviceId = deviceShieldId,
              deviceName = deviceName,
              reason = "Unauthorized Google browser login: $attemptedEmail",
            )
            adminLockoutStatusFlow.value = nextLock
            if (nextLock.locked) {
              adminOnlineLoginErrorFlow.value =
                "Device permanently blocked from Admin login after 5 failed attempts."
            } else {
              showAdminLoginDialogFlow.value = false
              nonAdminDeniedEmailFlow.value = attemptedEmail.ifBlank { "Public Gmail" }
            }
          }
        },
        onAuthError = { msg ->
          isAdminAuthInProgressFlow.value = false
          showAuthCancelledDialogFlow.value = false
          adminAuthErrorFlow.value = msg
        },
      )
    }
  }

  fun checkPendingGoogleLogin() {
    viewModelScope.launch {
      consumePendingGoogleAuthIfAny(
        repo = repo,
        onAdminAuthSuccess = { email ->
          showAdminLoginDialogFlow.value = false
          handleAdminSignedIn(email = email, isGoogle = true)
        },
        onNotAdmin = { attemptedEmail ->
          viewModelScope.launch {
            val nextLock = repo.recordFailedAdminLoginAttempt(
              deviceId = deviceShieldId,
              deviceName = deviceName,
              reason = "Unauthorized Google account: $attemptedEmail",
            )
            adminLockoutStatusFlow.value = nextLock
            if (nextLock.locked) {
              adminOnlineLoginErrorFlow.value =
                "Device permanently blocked from Admin login after 5 failed attempts."
            } else {
              showAdminLoginDialogFlow.value = false
              nonAdminDeniedEmailFlow.value = attemptedEmail.ifBlank { "Public Gmail" }
            }
          }
        },
      )
    }
  }

  private fun handleAdminSignedIn(email: String, isGoogle: Boolean) {
    isAdminAuthInProgressFlow.value = false
    showAuthCancelledDialogFlow.value = false
    authCancelledDiagnosticFlow.value = null
    val curLock = adminLockoutStatusFlow.value
    if (!curLock.locked && curLock.failedAttempts > 0) {
      viewModelScope.launch {
        repo.unlockAdminLockout(deviceShieldId, deviceName)
        adminLockoutStatusFlow.value = AdminLockoutStatus()
      }
    }
    vipStateFlow.update {
      it.copy(
        isAdmin = true,
        isGoogleAdmin = isGoogle || it.isGoogleAdmin,
        adminEmail = email,
        isBlocked = false,
        blockReason = "",
      )
    }
    showAdminDialogFlow.value = true
    refreshAdminDashboardData(showNotice = false)
  }

  fun changeAdminOnlinePassword(
    currentPassword: String,
    newPassword: String,
    confirmPassword: String,
  ) {
    adminPasswordChangeErrorFlow.value = null
    adminPasswordChangeSuccessFlow.value = null
    val isGoogle = vipStateFlow.value.isGoogleAdmin
    if (!isGoogle && currentPassword.isEmpty()) {
      adminPasswordChangeErrorFlow.value = "Please enter your current password."
      return
    }
    if (newPassword.length < 6) {
      adminPasswordChangeErrorFlow.value = "New password must be at least 6 characters long."
      return
    }
    if (newPassword != confirmPassword) {
      adminPasswordChangeErrorFlow.value = "New passwords do not match."
      return
    }
    if (isAdminPasswordChangingFlow.value) return
    isAdminPasswordChangingFlow.value = true

    viewModelScope.launch {
      val result = repo.changeAdminOnlinePassword(
        currentPassword = currentPassword,
        newPassword = newPassword,
        deviceId = deviceShieldId,
        deviceName = deviceName,
      )
      isAdminPasswordChangingFlow.value = false
      result.onSuccess {
        adminPasswordChangeSuccessFlow.value =
          "Password updated in Firebase Vault! All other sessions invalidated."
        adminNoticeFlow.value = "Admin vault password rotated successfully."
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminPasswordChangeErrorFlow.value =
          err.localizedMessage ?: "Failed to update password."
      }
    }
  }

  fun clearAdminPasswordChangeMessages() {
    adminPasswordChangeErrorFlow.value = null
    adminPasswordChangeSuccessFlow.value = null
  }

  fun saveAdminVaultPasswords(
    freePassword: String,
    vipPassword: String,
    vercelAdminSecret: String = "",
  ) {
    if (!IntegrityGuard.verifyOrExit(app)) return
    if (!vipStateFlow.value.isAdmin) return
    vaultSecretsErrorFlow.value = null
    vaultSecretsSuccessFlow.value = null
    val cleanFree = freePassword.trim()
    val cleanVip = vipPassword.trim()
    if (cleanFree.isEmpty() || cleanVip.isEmpty()) {
      vaultSecretsErrorFlow.value = "Both File 1 (Free) and File 2 (VIP) archive passwords are required."
      return
    }
    if (isVaultSecretsSavingFlow.value) return
    isVaultSecretsSavingFlow.value = true

    viewModelScope.launch {
      val result = repo.saveAdminRuntimeVaultPasswords(
        freePassword = cleanFree,
        vipPassword = cleanVip,
        currentConfig = globalConfigFlow.value,
        vercelAdminSecret = vercelAdminSecret.ifBlank { vercelAdminSecretsFlow.value.adminSecret },
      )
      isVaultSecretsSavingFlow.value = false
      result.onSuccess { status ->
        vaultSecretsStatusFlow.value = status
        globalConfigFlow.value = repo.loadCachedGlobalConfig()
        val vercelTag = if (status.sealedByVercel) " + Vercel Master Sealed" else ""
        vaultSecretsSuccessFlow.value =
          "Vault passwords synced (Free v${status.freeVaultVersion} · VIP v${status.vipVaultVersion}$vercelTag)."
        adminNoticeFlow.value =
          "GitHub archive passwords rotated & synced$vercelTag."
      }.onFailure { err ->
        vaultSecretsErrorFlow.value =
          err.localizedMessage ?: "Failed to save runtime archive passwords."
      }
    }
  }

  fun clearAdminVaultSecretMessages() {
    vaultSecretsErrorFlow.value = null
    vaultSecretsSuccessFlow.value = null
  }

  fun clearVercelVerifyMessages() {
    vercelVerifyMessageFlow.value = null
    vercelVerifyOkFlow.value = null
  }

  fun saveVercelSetupDraft(
    rawUrl: String,
    hmacSecret: String,
    requestPass: String,
    adminSecret: String,
    masterKey: String,
    usingBuiltinPassport: Boolean = false,
  ) {
    if (!vipStateFlow.value.isAdmin) return
    val current = vercelAdminSecretsFlow.value
    val updated = current.copy(
      endpointUrl = rawUrl.trim(),
      hmacSecret = hmacSecret.trim(),
      requestPass = requestPass.trim(),
      adminSecret = adminSecret.trim(),
      masterKey = masterKey.trim(),
      usingBuiltinPassport = usingBuiltinPassport,
    )
    vercelAdminSecretsFlow.value = updated
    repo.saveAdminVercelDraft(updated)
  }

  fun resetVercelToBuiltinPassport(currentUrl: String) {
    if (!vipStateFlow.value.isAdmin) return
    val next = repo.resetVercelToBuiltinPassport(currentUrl)
    if (next == null) {
      vercelVerifyOkFlow.value = false
      vercelVerifyMessageFlow.value = "Failed to load native .so Hidden Passport (verify app integrity)."
      return
    }
    vercelAdminSecretsFlow.value = next
    vercelVerifyOkFlow.value = null
    vercelVerifyMessageFlow.value = "Native libariyan_shield.so Hidden Passport restored."
    adminNoticeFlow.value = "Built-in .so Hidden Passport active — paste Vercel URL & tap Verify!"
  }

  fun verifyAndPinVercelEndpoint(
    rawUrl: String,
    hmacSecret: String = "",
    requestPass: String = "",
    adminSecret: String = "",
    masterKey: String = "",
  ) {
    if (!IntegrityGuard.verifyOrExit(app)) return
    if (!vipStateFlow.value.isAdmin) return
    if (vercelVerifyInProgressFlow.value) return
    vercelVerifyInProgressFlow.value = true
    vercelVerifyOkFlow.value = null
    vercelVerifyMessageFlow.value = "1/4 · Verifying Vercel Gateway with .so Hidden Passport…"

    viewModelScope.launch {
      val cleanUrl = rawUrl.trim()
      val currentSecrets = vercelAdminSecretsFlow.value
      val builtin = repo.resolveBuiltinGatewayCredentials()
      val useBuiltin = currentSecrets.usingBuiltinPassport ||
        (hmacSecret.isBlank() && requestPass.isBlank() && adminSecret.isBlank())

      if (useBuiltin && builtin == null) {
        vercelVerifyInProgressFlow.value = false
        vercelVerifyOkFlow.value = false
        vercelVerifyMessageFlow.value = "Native .so Hidden Passport unavailable (security check failed)."
        return@launch
      }

      val cleanHmac = if (useBuiltin && builtin != null) {
        builtin.hmacSecret
      } else {
        hmacSecret.trim().ifBlank { currentSecrets.hmacSecret }
      }
      val cleanReqPass = if (useBuiltin && builtin != null) {
        builtin.requestPass
      } else {
        requestPass.trim().ifBlank { currentSecrets.requestPass }
      }
      val cleanAdmin = if (useBuiltin && builtin != null) {
        builtin.adminSecret
      } else {
        adminSecret.trim().ifBlank { currentSecrets.adminSecret }
      }
      val cleanMaster = if (useBuiltin && builtin != null) {
        builtin.masterKey
      } else {
        masterKey.trim().ifBlank { currentSecrets.masterKey }
      }

      val pendingDraft = currentSecrets.copy(
        endpointUrl = cleanUrl,
        hmacSecret = cleanHmac,
        requestPass = cleanReqPass,
        adminSecret = cleanAdmin,
        masterKey = cleanMaster,
        usingBuiltinPassport = useBuiltin,
      )
      vercelAdminSecretsFlow.value = pendingDraft
      repo.saveAdminVercelDraft(pendingDraft)

      val res = withContext(Dispatchers.IO) {
        VercelApiClient.verifyAndPinEndpoint(
          rawUrl = cleanUrl,
          hmacSecret = cleanHmac,
          adminSecret = cleanAdmin,
          requestPass = cleanReqPass,
        )
      }
      if (!res.ok) {
        vercelVerifyInProgressFlow.value = false
        vercelVerifyOkFlow.value = false
        vercelVerifyMessageFlow.value = res.message
        return@launch
      }

      vercelVerifyMessageFlow.value = "2/4 · SSL/TLS SPKI Pin & Hidden Passport confirmed…"
      vercelVerifyMessageFlow.value = "3/4 · Syncing API & TLS Pin to Firebase and V5 apps…"
      val saveRes = repo.saveVerifiedVercelConfig(
        normalizedUrl = res.normalizedUrl,
        certPinsCsv = res.certPinsCsv,
        hmacSecret = cleanHmac,
        requestPass = cleanReqPass,
        adminSecret = cleanAdmin,
        currentConfig = globalConfigFlow.value,
      )
      if (saveRes.isFailure) {
        vercelVerifyInProgressFlow.value = false
        vercelVerifyOkFlow.value = false
        vercelVerifyMessageFlow.value = saveRes.exceptionOrNull()?.localizedMessage
          ?: "Failed to save Vercel config to Firebase."
        return@launch
      }

      val updatedCfg = saveRes.getOrThrow()
      globalConfigFlow.value = updatedCfg
      val savedSecrets = VercelAdminSecrets(
        endpointUrl = updatedCfg.vercelApiUrl,
        certPinsCsv = updatedCfg.vercelCertPins,
        hmacSecret = updatedCfg.vercelHmacKey,
        requestPass = updatedCfg.vercelRequestPass,
        adminSecret = cleanAdmin,
        masterKey = cleanMaster,
        usingBuiltinPassport = useBuiltin,
      )
      vercelAdminSecretsFlow.value = savedSecrets
      repo.saveAdminVercelDraft(savedSecrets)

      // Stage 4: Automatically seal & sync Free/VIP archive vault passwords through the new Vercel API
      val vault = vaultSecretsStatusFlow.value
      var vaultAutoSealed = false
      var vaultWarning = ""
      if (vault.freePassword.isNotBlank() && vault.vipPassword.isNotBlank()) {
        vercelVerifyMessageFlow.value = "4/4 · Sealing Free & VIP Vault keys into Vercel API…"
        val sealRes = repo.saveAdminRuntimeVaultPasswords(
          freePassword = vault.freePassword,
          vipPassword = vault.vipPassword,
          currentConfig = updatedCfg,
          vercelAdminSecret = cleanAdmin,
        )
        sealRes.onSuccess { newStatus ->
          vaultSecretsStatusFlow.value = newStatus
          vaultAutoSealed = newStatus.sealedByVercel
          repo.fetchGlobalConfigOnce(force = true).let { refreshed ->
            globalConfigFlow.value = refreshed
          }
        }.onFailure { err ->
          vaultWarning = err.localizedMessage ?: "Vault auto-seal warning"
        }
      }

      vercelVerifyInProgressFlow.value = false
      if (vaultWarning.isNotBlank()) {
        vercelVerifyOkFlow.value = true
        vercelVerifyMessageFlow.value =
          "API & TLS Pin configured! (Vault warning: $vaultWarning)"
        adminNoticeFlow.value = "Vercel V5 API & TLS Pin configured (check Vault password sync)."
      } else {
        vercelVerifyOkFlow.value = true
        vercelVerifyMessageFlow.value = if (vaultAutoSealed) {
          "100% auto-setup complete! .so Hidden Passport, API, TLS Pin, Web Admin Panel & Free/VIP Vault all synced."
        } else {
          "Verified & TLS Pinned! Optionally save Free/VIP Vault keys below or run passwordless .a9xbd files directly."
        }
        adminNoticeFlow.value = "Vercel V5 API verified, configured & TLS pinned across all V5 apps!"
      }
    }
  }

  fun markTamperAlertRead(alertId: String) {
    if (!vipStateFlow.value.isAdmin) return
    viewModelScope.launch {
      repo.markTamperAlertRead(alertId).onSuccess {
        adminTamperAlertsFlow.update { list ->
          list.map { if (it.id == alertId || it.alertId == alertId) it.copy(read = true) else it }
        }
      }
    }
  }

  fun dismissTamperAlert(alertId: String) {
    if (!vipStateFlow.value.isAdmin) return
    viewModelScope.launch {
      repo.deleteTamperAlert(alertId).onSuccess {
        adminTamperAlertsFlow.update { list ->
          list.filterNot { it.id == alertId || it.alertId == alertId }
        }
        adminNoticeFlow.value = "Tamper alert cleared."
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to dismiss alert."
      }
    }
  }

  private fun maybeNotifyAdminOfUnreadTamperAlerts(alerts: List<TamperAlertRecord>) {
    val unread = alerts.filter { !it.read && it.id !in notifiedTamperAlertIds }
    if (unread.isEmpty()) return
    unread.forEach { notifiedTamperAlertIds.add(it.id) }
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val perm = ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS)
        if (perm != PackageManager.PERMISSION_GRANTED) return
      }
      val nm = app.getSystemService(NotificationManager::class.java) ?: return
      val channelId = "ariyan_admin_alerts_v5"
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val ch = NotificationChannel(
          channelId,
          "Admin Intruder Alerts",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Notifies Admin when a device triggers Tamper Shield lock"
        }
        nm.createNotificationChannel(ch)
      }
      val latest = unread.first()
      val count = unread.size
      val title = if (count == 1) {
        "Tamper Blocked: ${latest.deviceName.ifBlank { "Unknown Device" }}"
      } else {
        "$count New Tamper Intruders Blocked"
      }
      val body = "${latest.reason} (ID ${latest.deviceId.take(10).uppercase()})"
      val notif = NotificationCompat.Builder(app, channelId)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .build()
      nm.notify(9506, notif)
    } catch (_: Throwable) {
    }
  }

  fun onScriptUriPickedForPyLock(uri: Uri) {
    pyLockToolFlow.update {
      it.copy(
        isProcessing = true,
        syntaxMessage = "Uploading file…",
        encryptedCode = "",
        outputBytes = ByteArray(0),
        outputFileName = "",
        error = null,
        success = null,
      )
    }
    viewModelScope.launch {
      val readRes = withContext(Dispatchers.IO) {
        runCatching {
          var displayName = "file.bin"
          app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
              val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
              if (idx >= 0) {
                displayName = cursor.getString(idx).orEmpty().ifBlank { displayName }
              }
            }
          }
          val bytes = app.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes()
          } ?: ByteArray(0)
          require(bytes.isNotEmpty()) { "Selected file is empty." }
          require(bytes.size <= 10 * 1024 * 1024) { "File is too large (max 10 MB)." }
          displayName to bytes
        }
      }
      readRes.onSuccess { (name, bytes) ->
        onAnyFilePickedForLock(name, bytes)
      }.onFailure { err ->
        pyLockToolFlow.update {
          it.copy(
            isProcessing = false,
            error = err.localizedMessage ?: "Could not upload selected file.",
          )
        }
      }
    }
  }

  fun onAnyFilePickedForLock(rawFileName: String, rawBytes: ByteArray) {
    val cleanName = rawFileName.trim().ifBlank { "file.bin" }
    if (rawBytes.isEmpty()) {
      pyLockToolFlow.value = PyLockToolState(
        sourceFileName = cleanName,
        error = "Selected file is empty.",
      )
      return
    }
    if (rawBytes.size > 10 * 1024 * 1024) {
      pyLockToolFlow.value = PyLockToolState(
        sourceFileName = cleanName,
        error = "File is too large (max 10 MB).",
      )
      return
    }

    val isA9xbdBlob = run {
      val mk = com.example.python.RuntimeVault.resolveAppExclusiveMasterKey(app)
      if (mk != null) {
        try {
          PyLockCipher.isA9xbdBytes(rawBytes, mk)
        } finally {
          mk.fill(0)
        }
      } else {
        false
      }
    }
    if (isA9xbdBlob) {
      pyLockToolFlow.value = PyLockToolState(
        sourceFileName = cleanName,
        sourceRawBytes = rawBytes,
        sourceBytes = rawBytes.size,
        isPythonFile = false,
        isAlreadyLockedFile = true,
        detectedLockFormat = "A9XBD (App-Exclusive Stealth · No Pass)",
        syntaxValid = true,
        syntaxMessage = ".a9xbd opaque stealth container detected — tap Unlock (bound to native .so shield)",
      )
      return
    }

    if (PyLockCipher.isArAppBytes(rawBytes)) {
      pyLockToolFlow.value = PyLockToolState(
        sourceFileName = cleanName,
        sourceRawBytes = rawBytes,
        sourceBytes = rawBytes.size,
        isPythonFile = false,
        isAlreadyLockedFile = true,
        detectedLockFormat = "ARAPP501 (App-Exclusive · No Pass)",
        syntaxValid = true,
        syntaxMessage = "ARAPP501 App-Only locked file detected — tap Unlock (bound to this app's .so shield)",
      )
      return
    }

    if (PyLockCipher.isArLockBytes(rawBytes)) {
      pyLockToolFlow.value = PyLockToolState(
        sourceFileName = cleanName,
        sourceRawBytes = rawBytes,
        sourceBytes = rawBytes.size,
        isPythonFile = false,
        isAlreadyLockedFile = true,
        detectedLockFormat = "ARLOCK01 (AES-256-GCM)",
        syntaxValid = true,
        syntaxMessage = "ARLOCK01 encrypted vault detected — select password & tap Unlock",
      )
      return
    }

    val isPyExt = cleanName.endsWith(".py", ignoreCase = true)
    val decodedText = if (rawBytes.size <= 2_000_000) {
      String(rawBytes, Charsets.UTF_8).removePrefix("\uFEFF")
    } else {
      ""
    }
    if (decodedText.isNotEmpty() && PyLockCipher.isArAppScript(decodedText)) {
      pyLockToolFlow.value = PyLockToolState(
        sourceFileName = cleanName,
        sourceContent = decodedText,
        sourceRawBytes = rawBytes,
        sourceBytes = rawBytes.size,
        isPythonFile = true,
        isAlreadyLockedFile = true,
        detectedLockFormat = "ARAPP501 (.py App-Exclusive · No Pass)",
        syntaxValid = true,
        syntaxMessage = "ARAPP501 App-Only Python script detected — blocked outside app; tap Unlock",
      )
      return
    }
    if (decodedText.isNotEmpty() && PyLockCipher.isPyLockScript(decodedText)) {
      pyLockToolFlow.value = PyLockToolState(
        sourceFileName = cleanName,
        sourceContent = decodedText,
        sourceRawBytes = rawBytes,
        sourceBytes = rawBytes.size,
        isPythonFile = true,
        isAlreadyLockedFile = true,
        detectedLockFormat = "PYLOCK01 (Python Shield)",
        syntaxValid = true,
        syntaxMessage = "PYLOCK01 locked Python script detected — select password & tap Unlock",
      )
      return
    }

    if (!isPyExt) {
      pyLockToolFlow.value = PyLockToolState(
        sourceFileName = cleanName,
        sourceContent = "",
        sourceRawBytes = rawBytes,
        sourceBytes = rawBytes.size,
        isPythonFile = false,
        isAlreadyLockedFile = false,
        detectedLockFormat = "UNIVERSAL (ARLOCK01 · AES-256-GCM)",
        syntaxValid = true,
        syntaxMessage = "Ready to lock with ARLOCK01 AES-256-GCM",
      )
      return
    }

    if (decodedText.isBlank()) {
      pyLockToolFlow.value = PyLockToolState(
        sourceFileName = cleanName,
        error = "Selected Python file is empty or unreadable.",
      )
      return
    }
    pyLockToolFlow.value = PyLockToolState(
      sourceFileName = cleanName,
      sourceContent = decodedText,
      sourceRawBytes = rawBytes,
      sourceBytes = rawBytes.size,
      isPythonFile = true,
      isAlreadyLockedFile = false,
      detectedLockFormat = "PYLOCK01 (Python)",
      syntaxValid = false,
      syntaxMessage = "Checking Python syntax & code integrity…",
      isProcessing = true,
    )
    viewModelScope.launch {
      val checkRes = withContext(Dispatchers.Default) {
        PythonRuntimeManager.validatePythonSyntax(app, decodedText)
      }
      val isOk = checkRes == "OK"
      pyLockToolFlow.update {
        it.copy(
          isProcessing = false,
          syntaxValid = isOk,
          syntaxMessage = if (isOk) "Python syntax valid (PYLOCK01 ready)" else checkRes,
          error = if (isOk) null else checkRes,
        )
      }
    }
  }

  fun onScriptPickedForPyLock(rawFileName: String, rawContent: String) {
    val cleanName = rawFileName.trim().ifBlank { "main3.py" }
    val normalizedName = if (cleanName.endsWith(".py", ignoreCase = true)) cleanName else "$cleanName.py"
    onAnyFilePickedForLock(normalizedName, rawContent.removePrefix("\uFEFF").toByteArray(Charsets.UTF_8))
  }

  fun downloadLockedPyScriptToDownloads(onNeedSafFallback: (fileName: String, mimeType: String) -> Unit) {
    val cur = pyLockToolFlow.value
    val payloadBytes = if (cur.outputBytes.isNotEmpty()) {
      cur.outputBytes
    } else if (cur.encryptedCode.isNotEmpty()) {
      cur.encryptedCode.toByteArray(Charsets.UTF_8)
    } else {
      return
    }
    val fileName = cur.outputFileName.ifBlank { "locked_file.arlock" }
    val mimeType = cur.outputMimeType.ifBlank { "application/octet-stream" }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      onNeedSafFallback(fileName, mimeType)
      return
    }
    pyLockToolFlow.update { it.copy(isProcessing = true, error = null) }
    viewModelScope.launch {
      val res = withContext(Dispatchers.IO) {
        runCatching {
          val resolver = app.contentResolver
          val uniqueName = fileName
          val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, uniqueName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(
              MediaStore.Downloads.RELATIVE_PATH,
              "${Environment.DIRECTORY_DOWNLOADS}/ARIYAN_LOCKED",
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
          }
          val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore insert returned null")
          try {
            resolver.openOutputStream(itemUri)?.use { out ->
              out.write(payloadBytes)
              out.flush()
            } ?: error("Cannot open Downloads output stream")
            val readyValues = ContentValues().apply {
              put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, readyValues, null, null)
          } catch (writeErr: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw writeErr
          }
          uniqueName
        }
      }
      res.onSuccess { savedName ->
        pyLockToolFlow.update {
          it.copy(
            isProcessing = false,
            error = null,
            success = "Saved directly to Downloads/ARIYAN_LOCKED/$savedName",
          )
        }
        adminNoticeFlow.value = "Saved $savedName to Downloads/ARIYAN_LOCKED/"
      }.onFailure {
        pyLockToolFlow.update { it.copy(isProcessing = false) }
        onNeedSafFallback(fileName, mimeType)
      }
    }
  }

  private fun resolveSelectedLockPassword(
    mode: PyLockPasswordMode,
    customPassword: String,
  ): Pair<String?, String?> {
    if (mode == PyLockPasswordMode.APP_EXCLUSIVE) {
      return "" to null
    }
    val password = when (mode) {
      PyLockPasswordMode.FREE_VAULT -> vaultSecretsStatusFlow.value.freePassword.trim()
      PyLockPasswordMode.VIP_VAULT -> vaultSecretsStatusFlow.value.vipPassword.trim()
      PyLockPasswordMode.CUSTOM -> customPassword.trim()
      PyLockPasswordMode.APP_EXCLUSIVE -> ""
    }
    if (password.length < 4) {
      val hint = when (mode) {
        PyLockPasswordMode.FREE_VAULT -> "File 1 (Free) Vault password is not set (or under 4 chars). Configure it in Security tab first."
        PyLockPasswordMode.VIP_VAULT -> "File 2 (VIP) Vault password is not set (or under 4 chars). Configure it in Security tab first."
        PyLockPasswordMode.CUSTOM -> "Password must be at least 4 characters long."
        PyLockPasswordMode.APP_EXCLUSIVE -> ""
      }
      return null to hint
    }
    return password to null
  }

  fun encryptSelectedScriptWithPyLock(
    mode: PyLockPasswordMode,
    customPassword: String,
    keepExactName: Boolean,
  ) {
    if (!IntegrityGuard.verifyOrExit(app)) return
    if (!vipStateFlow.value.isAdmin) return
    val current = pyLockToolFlow.value
    if (current.sourceRawBytes.isEmpty() && current.sourceContent.isBlank()) {
      pyLockToolFlow.update { it.copy(error = "Please upload a file first.") }
      return
    }
    if (current.isPythonFile && !current.syntaxValid) {
      pyLockToolFlow.update { it.copy(error = current.syntaxMessage.ifBlank { "Fix Python syntax error first." }) }
      return
    }
    if (mode != PyLockPasswordMode.APP_EXCLUSIVE) {
      val (password, hint) = resolveSelectedLockPassword(mode, customPassword)
      if (password == null) {
        pyLockToolFlow.update { it.copy(error = hint, success = null) }
        return
      }
    }
    if (current.isProcessing) return
    pyLockToolFlow.update { it.copy(isProcessing = true, error = null, success = null) }

    val baseName = current.sourceFileName.ifBlank { "file.bin" }
    val usePyLockFormat = current.isPythonFile && !current.isAlreadyLockedFile && current.sourceContent.isNotBlank()

    viewModelScope.launch {
      if (mode == PyLockPasswordMode.APP_EXCLUSIVE) {
        val rawInput = if (usePyLockFormat) {
          current.sourceContent.toByteArray(Charsets.UTF_8)
        } else if (current.sourceRawBytes.isNotEmpty()) {
          current.sourceRawBytes
        } else {
          current.sourceContent.toByteArray(Charsets.UTF_8)
        }
        val outName = when {
          keepExactName -> baseName
          baseName.endsWith(".py", ignoreCase = true) -> "${baseName.dropLast(3)}.a9xbd"
          baseName.endsWith(".a9xbd", ignoreCase = true) -> baseName
          else -> "$baseName.a9xbd"
        }
        val result = withContext(Dispatchers.Default) {
          runCatching {
            val masterKey = com.example.python.RuntimeVault.resolveAppExclusiveMasterKey(app)
              ?: error("Native shield key unavailable — build/tamper integrity failed.")
            try {
              val lockedBytes = PyLockCipher.encryptA9xbdBytes(
                rawBytes = rawInput,
                originalFileName = baseName,
                masterKey32 = masterKey,
              )
              val roundTrip = PyLockCipher.tryUnlockA9xbdBytes(lockedBytes, masterKey)
              check(roundTrip != null && roundTrip.rawBytes.contentEquals(rawInput)) {
                "Self-verification failed after .a9xbd cloaking."
              }
              lockedBytes
            } finally {
              masterKey.fill(0)
            }
          }
        }
        result.onSuccess { lockedBytes ->
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              encryptedCode = "",
              outputBytes = lockedBytes,
              isBinaryOutput = true,
              outputMimeType = "application/octet-stream",
              outputFileName = outName,
              error = null,
              success = "Cloaked '$outName' (${lockedBytes.size} B · Opaque .a9xbd App-Only · No Pass)!",
            )
          }
          adminNoticeFlow.value = "Cloaked $outName (.a9xbd App-Exclusive) & verified!"
        }.onFailure { err ->
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              error = err.localizedMessage ?: "Failed to cloak file into .a9xbd.",
              success = null,
            )
          }
        }
        return@launch
      }

      val password = resolveSelectedLockPassword(mode, customPassword).first!!
      if (usePyLockFormat) {
        val outName = if (keepExactName || baseName.startsWith("protected_", ignoreCase = true)) {
          baseName
        } else {
          "protected_$baseName"
        }
        val result = withContext(Dispatchers.Default) {
          runCatching {
            val protectedScript = PyLockCipher.encryptToLoaderScript(
              sourceText = current.sourceContent,
              password = password,
            )
            val roundTrip = PyLockCipher.tryUnlockLoader(protectedScript, password)
            check(roundTrip == current.sourceContent) {
              "Self-verification failed after encryption."
            }
            protectedScript
          }
        }
        result.onSuccess { protectedCode ->
          val bytes = protectedCode.toByteArray(Charsets.UTF_8)
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              encryptedCode = protectedCode,
              outputBytes = bytes,
              isBinaryOutput = false,
              outputMimeType = "text/x-python",
              outputFileName = outName,
              error = null,
              success = "Locked '$outName' (PYLOCK01 · 200k PBKDF2-SHA256). Ready to download!",
            )
          }
          adminNoticeFlow.value = "Locked $outName (PYLOCK01) and verified!"
        }.onFailure { err ->
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              error = err.localizedMessage ?: "Failed to encrypt script.",
              success = null,
            )
          }
        }
      } else {
        val rawInput = if (current.sourceRawBytes.isNotEmpty()) {
          current.sourceRawBytes
        } else {
          current.sourceContent.toByteArray(Charsets.UTF_8)
        }
        val outName = if (keepExactName) baseName else "$baseName.arlock"
        val result = withContext(Dispatchers.Default) {
          runCatching {
            val lockedBytes = PyLockCipher.encryptAnyFileBytes(
              rawBytes = rawInput,
              originalFileName = baseName,
              password = password,
            )
            val roundTrip = PyLockCipher.tryUnlockAnyFileBytes(lockedBytes, password)
            check(roundTrip != null && roundTrip.rawBytes.contentEquals(rawInput)) {
              "Self-verification failed after ARLOCK01 encryption."
            }
            lockedBytes
          }
        }
        result.onSuccess { lockedBytes ->
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              encryptedCode = "",
              outputBytes = lockedBytes,
              isBinaryOutput = true,
              outputMimeType = "application/octet-stream",
              outputFileName = outName,
              error = null,
              success = "Locked '$outName' (${lockedBytes.size} B · ARLOCK01 AES-256-GCM). Ready to download!",
            )
          }
          adminNoticeFlow.value = "Locked $outName (ARLOCK01) and verified!"
        }.onFailure { err ->
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              error = err.localizedMessage ?: "Failed to lock file.",
              success = null,
            )
          }
        }
      }
    }
  }

  fun unlockSelectedLockedFile(
    mode: PyLockPasswordMode,
    customPassword: String,
  ) {
    if (!IntegrityGuard.verifyOrExit(app)) return
    if (!vipStateFlow.value.isAdmin) return
    val current = pyLockToolFlow.value
    if (!current.isAlreadyLockedFile) {
      pyLockToolFlow.update { it.copy(error = "Upload an .a9xbd, PYLOCK01, ARLOCK01, or ARAPP501 locked file first.") }
      return
    }
    val isA9xbd = current.detectedLockFormat.startsWith("A9XBD")
    val isAppExclusive = isA9xbd || current.detectedLockFormat.startsWith("ARAPP501")
    if (!isAppExclusive) {
      val (password, hint) = resolveSelectedLockPassword(mode, customPassword)
      if (password == null) {
        pyLockToolFlow.update { it.copy(error = hint, success = null) }
        return
      }
    }
    if (current.isProcessing) return
    pyLockToolFlow.update { it.copy(isProcessing = true, error = null, success = null) }

    viewModelScope.launch {
      if (isAppExclusive) {
        val decrypted = withContext(Dispatchers.Default) {
          val masterKey = com.example.python.RuntimeVault.resolveAppExclusiveMasterKey(app)
            ?: return@withContext null
          try {
            if (isA9xbd) {
              PyLockCipher.tryUnlockA9xbdBytes(current.sourceRawBytes, masterKey)
            } else if (current.isPythonFile && current.sourceContent.isNotEmpty()) {
              PyLockCipher.tryUnlockAppExclusivePyScript(current.sourceContent, masterKey)
            } else {
              PyLockCipher.tryUnlockAppExclusiveBytes(current.sourceRawBytes, masterKey)
            }
          } finally {
            masterKey.fill(0)
          }
        }
        if (decrypted != null) {
          val fallbackName = if (isA9xbd) {
            current.sourceFileName.removeSuffix(".a9xbd").ifBlank { "unlocked_file.bin" }
          } else {
            current.sourceFileName.removeSuffix(".arapp").removePrefix("protected_").ifBlank { "unlocked_file.bin" }
          }
          val outName = decrypted.originalFileName.ifBlank { fallbackName }
          val isTextOut = outName.endsWith(".py", ignoreCase = true) ||
            outName.endsWith(".txt", ignoreCase = true) ||
            outName.endsWith(".json", ignoreCase = true)
          val textPreview = if (isTextOut && decrypted.rawBytes.size <= 512_000) {
            String(decrypted.rawBytes, Charsets.UTF_8)
          } else {
            ""
          }
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              encryptedCode = textPreview,
              outputBytes = decrypted.rawBytes,
              isBinaryOutput = !isTextOut,
              outputMimeType = if (outName.endsWith(".py", ignoreCase = true)) "text/x-python" else "application/octet-stream",
              outputFileName = outName,
              error = null,
              success = "Unlocked '$outName' (${decrypted.rawBytes.size} B · Native .so verified)!",
            )
          }
          adminNoticeFlow.value = "Unlocked $outName!"
        } else {
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              error = "Failed to unlock container (native app key mismatch or tampered file).",
              success = null,
            )
          }
        }
        return@launch
      }

      val password = resolveSelectedLockPassword(mode, customPassword).first!!
      if (current.detectedLockFormat.startsWith("PYLOCK01")) {
        val unlockedText = withContext(Dispatchers.Default) {
          PyLockCipher.tryUnlockLoader(current.sourceContent, password)
        }
        if (unlockedText != null) {
          val outName = current.sourceFileName
            .removePrefix("protected_")
            .ifBlank { "unlocked_script.py" }
          val bytes = unlockedText.toByteArray(Charsets.UTF_8)
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              encryptedCode = unlockedText,
              outputBytes = bytes,
              isBinaryOutput = false,
              outputMimeType = "text/x-python",
              outputFileName = outName,
              error = null,
              success = "Unlocked '$outName' (${bytes.size} B) with matching password!",
            )
          }
          adminNoticeFlow.value = "Unlocked $outName successfully!"
        } else {
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              error = "Wrong password! PYLOCK01 decryption failed.",
              success = null,
            )
          }
        }
      } else {
        val decrypted = withContext(Dispatchers.Default) {
          PyLockCipher.tryUnlockAnyFileBytes(current.sourceRawBytes, password)
        }
        if (decrypted != null) {
          val outName = decrypted.originalFileName.ifBlank {
            current.sourceFileName.removeSuffix(".arlock").ifBlank { "unlocked_file.bin" }
          }
          val isTextOut = outName.endsWith(".py", ignoreCase = true) ||
            outName.endsWith(".txt", ignoreCase = true) ||
            outName.endsWith(".json", ignoreCase = true)
          val textPreview = if (isTextOut && decrypted.rawBytes.size <= 512_000) {
            String(decrypted.rawBytes, Charsets.UTF_8)
          } else {
            ""
          }
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              encryptedCode = textPreview,
              outputBytes = decrypted.rawBytes,
              isBinaryOutput = !isTextOut,
              outputMimeType = if (outName.endsWith(".py", ignoreCase = true)) "text/x-python" else "application/octet-stream",
              outputFileName = outName,
              error = null,
              success = "Unlocked '$outName' (${decrypted.rawBytes.size} B · AES-256-GCM tag verified)!",
            )
          }
          adminNoticeFlow.value = "Unlocked $outName successfully!"
        } else {
          pyLockToolFlow.update {
            it.copy(
              isProcessing = false,
              error = "Wrong password or tampered ARLOCK01 container!",
              success = null,
            )
          }
        }
      }
    }
  }

  fun clearPyLockMessages() {
    pyLockToolFlow.update { it.copy(error = null, success = null) }
  }

  fun clearPyLockTool() {
    pyLockToolFlow.value = PyLockToolState()
  }

  fun pinCurrentApkSignature() {
    if (!IntegrityGuard.verifyOrExit(app)) return
    if (!vipStateFlow.value.isAdmin) return
    val sha = currentSigningCertSha256.trim().lowercase()
    if (sha.length != 64) {
      adminNoticeFlow.value = "Cannot lock signature: invalid signing certificate fingerprint."
      return
    }
    adminNoticeFlow.value = null
    viewModelScope.launch {
      val existing = globalConfigFlow.value.pinnedCertHashes
      val merged = listOf(existing, sha)
        .filter { it.isNotBlank() }
        .joinToString(",")
      repo.updatePinnedCertHashes(merged, globalConfigFlow.value).onSuccess { updated ->
        globalConfigFlow.value = updated
        adminNoticeFlow.value = "APK signature lock enabled (${sha.take(12).uppercase()}...)."
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to pin APK signature."
      }
    }
  }

  fun clearPinnedApkSignatures() {
    if (!vipStateFlow.value.isAdmin) return
    adminNoticeFlow.value = null
    viewModelScope.launch {
      repo.updatePinnedCertHashes("", globalConfigFlow.value).onSuccess { updated ->
        globalConfigFlow.value = updated
        adminNoticeFlow.value = "APK signature lock disabled (open mode for dev/testing builds)."
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to clear pinned signatures."
      }
    }
  }

  fun dismissAuthCancelledDialog() {
    showAuthCancelledDialogFlow.value = false
  }

  fun dismissNonAdminDialog() {
    nonAdminDeniedEmailFlow.value = null
  }

  fun dismissAdminAuthError() {
    adminAuthErrorFlow.value = null
  }

  fun openAdminDialog() {
    if (!IntegrityGuard.verifyOrExit(app)) return
    if (vipStateFlow.value.isAdmin) {
      showAdminDialogFlow.value = true
      refreshAdminDashboardData(showNotice = false)
    } else {
      onHeaderLoginClicked()
    }
  }

  fun closeAdminDialog() {
    showAdminDialogFlow.value = false
    adminNoticeFlow.value = null
    clearAdminPasswordChangeMessages()
    clearAdminVaultSecretMessages()
  }

  fun signOutAdmin(credentialManager: CredentialManager) {
    showAdminDialogFlow.value = false
    clearAdminLists()
    clearAdminPasswordChangeMessages()
    vipStateFlow.update { it.copy(isAdmin = false, isGoogleAdmin = false, adminEmail = "") }
    repo.clearAdminVercelDraft()
    viewModelScope.launch {
      repo.signOutOnlineAdminSession()
    }
    signOutFromFirebase(
      credentialManager = credentialManager,
      scope = viewModelScope,
    )
  }

  fun clearVipError() {
    vipErrorFlow.value = null
  }

  fun clearAdminNotice() {
    adminNoticeFlow.value = null
  }

  fun activateVipKey(rawKey: String, onSuccessCloseDialog: () -> Unit = {}) {
    if (!IntegrityGuard.verifyOrExit(app)) return
    val clean = rawKey.trim()
    if (clean.isEmpty()) return
    vipErrorFlow.value = null
    vipStateFlow.update { it.copy(isVerifying = true) }
    viewModelScope.launch {
      val result = repo.activateVipKey(
        rawKey = clean,
        deviceId = deviceShieldId,
        deviceName = deviceName,
        pauseNewRedemptions = globalConfigFlow.value.blockNewRedemptions,
      )
      result.onSuccess { activated ->
        val finalState = activated.copy(isVerifying = false)
        applyVerifiedVipState(finalState)
        val hours = ((finalState.totalDurationSeconds + 3_599L) / 3_600L).coerceAtLeast(1L)
        vipUnlockCelebrationDurationFlow.value = formatKeyDurationHours(hours)
        vipUnlockCelebrationKeyFlow.value = finalState.activeKey
        onSuccessCloseDialog()
        viewModelScope.launch {
          repo.registerUserCheckInIfNeeded(
            deviceId = deviceShieldId,
            deviceName = deviceName,
            appVersion = BuildConfig.VERSION_NAME,
            vipActive = true,
          )
        }
      }.onFailure { err ->
        vipStateFlow.update { it.copy(isVerifying = false) }
        vipErrorFlow.value = when (err) {
          is VipActivationFailure -> err.message
          else -> err.localizedMessage ?: "Failed to verify VIP key. Please check connection."
        }
      }
    }
  }

  fun adminCreateKey(
    customKey: String,
    keyPrefix: String,
    totalHours: Int,
    maxUsers: Int,
    note: String,
  ) {
    adminNoticeFlow.value = null
    viewModelScope.launch {
      val res = repo.createAdminVipKey(
        customKey = customKey,
        keyPrefix = keyPrefix,
        durationHours = totalHours,
        maxUsers = maxUsers,
        note = note,
      )
      res.onSuccess { createdKey ->
        val label = formatKeyDurationHours(totalHours.toLong())
        adminNoticeFlow.value = "Created $label · $maxUsers users: $createdKey"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to create key"
      }
    }
  }

  fun adminBulkCreateKeys(
    count: Int,
    keyPrefix: String,
    totalHours: Int,
    maxUsers: Int,
    note: String,
  ) {
    adminNoticeFlow.value = null
    viewModelScope.launch {
      val res = repo.bulkCreateAdminVipKeys(
        count = count,
        keyPrefix = keyPrefix,
        durationHours = totalHours,
        maxUsers = maxUsers,
        note = note,
      )
      res.onSuccess { createdKeys ->
        val joined = createdKeys.joinToString("\n")
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("VIP Keys", joined))
        val label = formatKeyDurationHours(totalHours.toLong())
        adminNoticeFlow.value = "Created & copied ${createdKeys.size} keys ($label · $maxUsers users)"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Bulk generation failed"
      }
    }
  }

  fun adminRefreshKeys() {
    refreshAdminDashboardData(showNotice = true)
  }

  fun adminToggleKey(keyId: String, active: Boolean) {
    viewModelScope.launch {
      repo.setAdminKeyActive(keyId, active).onSuccess {
        adminNoticeFlow.value = if (active) "Enabled $keyId" else "Disabled $keyId"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to update key"
      }
    }
  }

  fun adminDeleteKey(keyId: String) {
    viewModelScope.launch {
      repo.deleteAdminKey(keyId).onSuccess {
        adminNoticeFlow.value = "Deleted key $keyId"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to delete key"
      }
    }
  }

  fun adminExtendKeyHours(keyId: String, extraHours: Int) {
    viewModelScope.launch {
      repo.extendAdminVipKeyHours(keyId, extraHours).onSuccess { nextHours ->
        adminNoticeFlow.value = "Extended $keyId -> ${formatKeyDurationHours(nextHours)}"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to extend key"
      }
    }
  }

  fun adminIncreaseKeySlots(keyId: String, extraSlots: Int) {
    viewModelScope.launch {
      repo.increaseAdminKeySlots(keyId, extraSlots).onSuccess { nextMax ->
        adminNoticeFlow.value = "Expanded $keyId limit -> $nextMax users"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to increase slots"
      }
    }
  }

  fun adminRevokeVipKey(keyId: String) {
    viewModelScope.launch {
      repo.adminRevokeVipKey(keyId).onSuccess {
        adminNoticeFlow.value = "Disabled VIP key $keyId"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to revoke key"
      }
    }
  }

  fun showAdminNotice(message: String) {
    adminNoticeFlow.value = message
  }

  fun adminPublishVipFreePost(
    enabled: Boolean,
    title: String,
    content: String,
    linkUrl: String,
  ) {
    adminNoticeFlow.value = null
    viewModelScope.launch {
      repo.publishVipFreePost(
        enabled = enabled,
        title = title,
        content = content,
        linkUrl = linkUrl,
      ).onSuccess {
        vipFreePostFlow.value = repo.loadCachedVipFreePost()
        adminNoticeFlow.value = if (enabled) {
          "Free VIP post published to Firebase!"
        } else {
          "Free VIP post hidden."
        }
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to update VIP post"
      }
    }
  }

  fun adminBlockDevice(targetDeviceId: String, targetDeviceName: String, reason: String = "Blocked by Admin") {
    viewModelScope.launch {
      repo.adminBlockDevice(
        targetDeviceId = targetDeviceId,
        targetDeviceName = targetDeviceName,
        reason = reason.trim().ifBlank { "Blocked by Admin" },
      ).onSuccess {
        adminNoticeFlow.value = "Blocked device: $targetDeviceName"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to block device"
      }
    }
  }

  fun adminUnblockDevice(targetDeviceId: String, targetDeviceName: String) {
    viewModelScope.launch {
      repo.adminUnblockDevice(targetDeviceId).onSuccess {
        adminNoticeFlow.value = "Unblocked device: $targetDeviceName"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to unblock device"
      }
    }
  }

  fun adminUnlockLockout(targetDeviceId: String, targetDeviceName: String) {
    viewModelScope.launch {
      repo.unlockAdminLockout(targetDeviceId, targetDeviceName).onSuccess {
        val label = targetDeviceName.ifBlank { targetDeviceId.take(10) }
        if (targetDeviceId == deviceShieldId) {
          adminLockoutStatusFlow.value = AdminLockoutStatus()
        }
        adminNoticeFlow.value = "Unlocked Admin Panel access for $label"
        refreshAdminDashboardData(showNotice = false)
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to unlock device lockout"
      }
    }
  }

  fun adminUpdateGlobalConfig(config: GlobalAppConfigRecord) {
    adminNoticeFlow.value = null
    viewModelScope.launch {
      repo.updateGlobalAppConfig(config).onSuccess {
        val updated = repo.loadCachedGlobalConfig()
        globalConfigFlow.value = updated
        applyTerminalBufferConfig(updated)
        adminNoticeFlow.value = "All server & UI settings saved!"
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to update configuration"
      }
    }
  }

  fun adminResetGlobalConfig() {
    adminNoticeFlow.value = null
    viewModelScope.launch {
      repo.resetGlobalAppConfigToDefaults().onSuccess {
        val updated = repo.loadCachedGlobalConfig()
        globalConfigFlow.value = updated
        applyTerminalBufferConfig(updated)
        adminNoticeFlow.value = "App customization reset to factory defaults!"
      }.onFailure { err ->
        adminNoticeFlow.value = err.localizedMessage ?: "Failed to reset defaults"
      }
    }
  }

  fun refreshOverlayPermission() {
    overlayPermissionFlow.value = Settings.canDrawOverlays(app)
  }

  fun onCommandInputChange(value: String) {
    commandInputFlow.value = value
  }

  fun startSession() {
    if (!IntegrityGuard.verifyOrExit(app)) return
    val cfg = globalConfigFlow.value
    val vip = vipStateFlow.value
    if (vip.isBlocked && !vip.isAdmin) {
      return
    }
    if (vip.vipActive && !vip.isAdmin && vip.remainingSeconds > LocalVipVaultStore.MAX_VIP_HOURS * 3600L + 120L) {
      revokeLocalVipState()
      val banReason = "VIP session exceeded 30-day (720h) maximum limit."
      VipAndPresenceRepository.reportTamperBanAsync(app, banReason)
      IntegrityGuard.triggerServerBanLock(app, banReason)
      return
    }
    if (cfg.maintenanceMode && !vip.isAdmin) {
      return
    }
    if (cfg.vipOnlyLaunch && !vip.vipActive && !vip.isAdmin) {
      vipErrorFlow.value = app.getString(R.string.vip_only_required)
      return
    }
    PythonRuntimeManager.startPythonSession(app)
  }

  fun stopSession() {
    PythonRuntimeManager.stopPythonSession(app, keepOverlayIfShowing = true)
  }

  fun restartSession() {
    if (!IntegrityGuard.verifyOrExit(app)) return
    val cfg = globalConfigFlow.value
    val vip = vipStateFlow.value
    if (vip.isBlocked && !vip.isAdmin) {
      return
    }
    if (vip.vipActive && !vip.isAdmin && vip.remainingSeconds > LocalVipVaultStore.MAX_VIP_HOURS * 3600L + 120L) {
      revokeLocalVipState()
      val banReason = "VIP session exceeded 30-day (720h) maximum limit."
      VipAndPresenceRepository.reportTamperBanAsync(app, banReason)
      IntegrityGuard.triggerServerBanLock(app, banReason)
      return
    }
    if (cfg.maintenanceMode && !vip.isAdmin) {
      return
    }
    if (cfg.vipOnlyLaunch && !vip.vipActive && !vip.isAdmin) {
      vipErrorFlow.value = app.getString(R.string.vip_only_required)
      return
    }
    if (cfg.autoClearOnRestart) {
      PythonRuntimeManager.clearTerminal()
    }
    PythonRuntimeManager.restartPythonSession(app)
  }

  fun deleteAccounts() {
    PythonRuntimeManager.deleteAccountsFile(app)
  }

  fun clearConsole() {
    PythonRuntimeManager.clearTerminal()
  }

  fun sendQuickInput(input: String) {
    val cfg = globalConfigFlow.value
    val vip = vipStateFlow.value
    if ((vip.isBlocked || cfg.terminalInputLocked) && !vip.isAdmin) return
    PythonRuntimeManager.sendCommand(app, input)
  }

  fun dismissUpdatePrompt() {
    if (PythonRuntimeManager.updateTelegramUrl.value != null) {
      PythonRuntimeManager.dismissUpdatePrompt()
    }
    if (globalConfigFlow.value.allowDismissUpdate || vipStateFlow.value.isAdmin) {
      val srvUrl = globalConfigFlow.value.forceUpdateUrl
      if (srvUrl.isNotBlank()) {
        dismissedServerUpdateUrlFlow.value = srvUrl
      }
    }
  }

  fun toggleFloatingOverlay() {
    if (!globalConfigFlow.value.allowFloatingWindow && !vipStateFlow.value.isAdmin) return
    if (!Settings.canDrawOverlays(app)) return
    if (PythonRuntimeManager.isOverlayVisible.value) {
      PythonRuntimeManager.hideFloatingOverlay(app)
    } else {
      PythonRuntimeManager.showFloatingOverlay(app)
    }
  }

  fun onAppMovedToBackground() {
    if (!globalConfigFlow.value.allowFloatingWindow && !vipStateFlow.value.isAdmin) return
    if (
      Settings.canDrawOverlays(app) &&
      PythonRuntimeManager.floatingModeEnabled.value &&
      (PythonRuntimeManager.isSessionActive() || PythonRuntimeManager.isBackgroundActive.value) &&
      !PythonRuntimeManager.isOverlayVisible.value
    ) {
      PythonRuntimeManager.showFloatingOverlay(app)
    }
  }

  fun sendCurrentCommand() {
    val cfg = globalConfigFlow.value
    val vip = vipStateFlow.value
    if ((vip.isBlocked || cfg.terminalInputLocked) && !vip.isAdmin) return
    val current = commandInputFlow.value
    val running = uiState.value.isRunningOrInstalling
    if (!running && current.isBlank()) return
    commandInputFlow.value = ""
    PythonRuntimeManager.sendCommand(app, current)
  }

  private data class BaseRunnerSnapshot(
    val runnerStatus: RunnerStatus,
    val statusDetail: String,
    val terminalLines: List<TerminalLine>,
    val isBackgroundActive: Boolean,
    val isOverlayVisible: Boolean,
  )

  private data class PackageBootstrapSnapshot(
    val status: PackageInstallStatus,
    val progressText: String,
    val progressFraction: Float,
    val errorDetail: String,
  )

  private data class VipPortalUiSnapshot(
    val vipState: VipAccessState,
    val vipErrorMessage: String?,
    val isVipSyncing: Boolean,
    val celebrationKey: String?,
    val celebrationDuration: String,
  )

  private data class AdminConfigSnapshot(
    val globalConfig: GlobalAppConfigRecord,
    val vipFreePost: VipFreePostRecord,
    val adminBlockedDevices: List<BlockedDeviceRecord>,
    val adminLockouts: List<AdminLockoutRecord>,
    val isAdminPasswordChanging: Boolean,
    val adminPasswordChangeError: String?,
    val adminPasswordChangeSuccess: String?,
    val isAdminSyncing: Boolean,
  )

  private data class AdminAuthUiSnapshot(
    val isAdminAuthInProgress: Boolean,
    val showAdminLoginDialog: Boolean,
    val showAdminDialog: Boolean,
    val showAuthCancelledDialog: Boolean,
    val authCancelledDiagnostic: String?,
    val nonAdminDeniedEmail: String?,
    val adminAuthError: String?,
    val adminOnlineLoginError: String?,
    val adminLockoutStatus: AdminLockoutStatus,
  )

  private data class VaultSecretsUiSnapshot(
    val status: AdminVaultSecretsStatus,
    val isSaving: Boolean,
    val error: String?,
    val success: String?,
  )

  private data class VercelAdminUiSnapshot(
    val tamperAlerts: List<TamperAlertRecord>,
    val secrets: VercelAdminSecrets,
    val verifyInProgress: Boolean,
    val verifyMessage: String?,
    val verifyOk: Boolean?,
  )

  private data class FirebaseMetaSnapshot(
    val vipPortal: VipPortalUiSnapshot,
    val adminKeys: List<VipKeyRecord>,
    val adminNotice: String?,
    val configSnapshot: AdminConfigSnapshot,
    val authUi: AdminAuthUiSnapshot,
    val adminUsers: List<AppUserRecord>,
    val usersLastSyncedMs: Long,
    val vaultUi: VaultSecretsUiSnapshot,
    val vercelUi: VercelAdminUiSnapshot,
  )
}
