package com.example.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.firebase.VipAndPresenceRepository
import com.example.python.IntegrityGuard
import com.example.python.PackageInstallStatus
import com.example.python.RunnerStatus
import com.example.python.TerminalLine
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CyberViolet
import com.example.ui.theme.DeepGoldSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassTopSpecular
import com.example.ui.theme.GoldSpecularBorder
import com.example.ui.theme.ImperialGoldBright
import com.example.ui.theme.ImperialObsidian
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianFrost
import com.example.ui.theme.ObsidianGoldGlass
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalAmber
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SovereignPanelBase
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun PyRunnerScreen() {
  val context = LocalContext.current
  val application = context.applicationContext as Application
  val activity = remember(context) { context.findActivity() }
  val credentialManager = remember(activity, context) { CredentialManager.create(activity ?: context) }
  val viewModel: PyRunnerViewModel = viewModel(
    factory = viewModelFactory {
      initializer {
        val dbId = application.getString(R.string.firestore_database_id)
        val firestore = FirebaseFirestore.getInstance(dbId)
        PyRunnerViewModel(
          app = application,
          repo = VipAndPresenceRepository(
            context = application,
            db = firestore,
          ),
        )
      }
    },
  )

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current
  val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)

  state.permanentLockReason?.let { lockReason ->
    PermanentCrackLockScreen(
      reason = lockReason,
      deviceShieldId = state.vipState.deviceShieldId,
    )
    return
  }

  LaunchedEffect(Unit) {
    val act = context.findActivity()
    IntegrityGuard.verifyOrExit(context, act)
    kotlinx.coroutines.delay(650L)
    IntegrityGuard.verifyOrExit(context, act)
  }

  val overlaySettingsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      viewModel.refreshOverlayPermission()
      if (Settings.canDrawOverlays(context)) {
        viewModel.toggleFloatingOverlay()
      }
    }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      viewModel.startSession()
    }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          IntegrityGuard.verifyOrExit(context, context.findActivity())
          viewModel.refreshOverlayPermission()
          viewModel.checkPendingGoogleLogin()
          viewModel.onAppForegrounded()
        }
        Lifecycle.Event.ON_STOP -> viewModel.onAppMovedToBackground()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val startWithPermissions: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (granted) {
        viewModel.startSession()
      } else {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    } else {
      viewModel.startSession()
    }
  }

  val onFloatingButtonClick: () -> Unit = {
    if (Settings.canDrawOverlays(context)) {
      viewModel.toggleFloatingOverlay()
    } else {
      val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
      )
      overlaySettingsLauncher.launch(intent)
    }
  }

  val infiniteTransition = rememberInfiniteTransition(label = "cyberLighting")
  val glowPhase by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1200f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 5200, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "glowPhase",
  )

  val orbBreath by infiniteTransition.animateFloat(
    initialValue = 0.08f,
    targetValue = 0.18f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 3200, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "orbBreath",
  )

  val isVip = state.vipState.vipActive
  val lightingMode = state.globalConfig.lightingMode.uppercase()
  val isLightingOff = lightingMode == "OFF"
  val lightingMultiplier = when (lightingMode) {
    "OFF" -> 0f
    "SUBTLE" -> 0.45f
    "TURBO" -> 1.45f
    else -> 1.0f
  }

  val neonEdgeBrush = if (isLightingOff) {
    SolidColor(if (isVip) RoyalGold.copy(alpha = 0.55f) else ElectricCyan.copy(alpha = 0.4f))
  } else {
    Brush.linearGradient(
      colors = if (isVip) {
        listOf(
          ImperialGoldBright,
          RoyalGold,
          NeonEmerald,
          ElectricCyan,
          CyberViolet,
          NeonMagenta,
          RoyalGold,
          ImperialGoldBright,
        )
      } else {
        listOf(ElectricCyan, NeonEmerald, CyberViolet, NeonMagenta, ElectricCyan)
      },
      start = Offset(glowPhase, 0f),
      end = Offset(glowPhase + 720f, 720f),
    )
  }

  val rgbSweepBrush = remember {
    Brush.sweepGradient(
      colors = listOf(
        SignalCrimson,
        SignalAmber,
        NeonEmerald,
        ElectricCyan,
        CyberViolet,
        NeonMagenta,
        SignalCrimson,
      ),
    )
  }

  val rgbAngle by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = if (lightingMode == "TURBO") 2000 else 3200, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "vipRgbAngle",
  )

  var showVipDialog by remember { mutableStateOf(false) }

  val openSafeExternalUrl: (String) -> Unit = { rawUrl ->
    val safeUrl = VipAndPresenceRepository.sanitizeHttpUrl(rawUrl)
    if (safeUrl.isNotEmpty()) {
      try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (_: Exception) {
      }
    }
  }

  state.updateTelegramUrl?.let { updateUrl ->
    val allowDismiss = state.globalConfig.allowDismissUpdate || state.vipState.isAdmin
    PremiumUpdateDialog(
      updateUrl = updateUrl,
      customTitle = state.globalConfig.forceUpdateTitle,
      allowDismiss = allowDismiss,
      neonEdgeBrush = neonEdgeBrush,
      onOpenLink = { openSafeExternalUrl(updateUrl) },
      onDismiss = viewModel::dismissUpdatePrompt,
    )
  }

  if (showVipDialog) {
    VipAccessDialog(
      vipState = state.vipState,
      vipErrorMessage = state.vipErrorMessage,
      vipFreePost = state.vipFreePost,
      isSyncing = state.isVipSyncing,
      vipWingsEnabled = state.globalConfig.vipWingsEnabled,
      vipWelcomeNote = state.globalConfig.vipWelcomeNote,
      supportUrl = state.globalConfig.supportUrl,
      channelUrl = state.globalConfig.channelUrl,
      rgbSweepBrush = rgbSweepBrush,
      rgbAngle = rgbAngle,
      onClearError = viewModel::clearVipError,
      onActivateKey = { enteredKey ->
        viewModel.activateVipKey(enteredKey) {
          showVipDialog = false
        }
      },
      onSyncStatus = viewModel::refreshVipPortalStatus,
      onOpenFreePostLink = openSafeExternalUrl,
      onOpenSupportUrl = openSafeExternalUrl,
      onOpenChannelUrl = openSafeExternalUrl,
      onDismiss = {
        viewModel.clearVipError()
        showVipDialog = false
      },
    )
  }

  if (state.showAdminLoginDialog && !state.vipState.isAdmin) {
    AdminLoginDialog(
      isAuthInProgress = state.isAdminAuthInProgress,
      loginError = state.adminOnlineLoginError,
      lockoutStatus = state.adminLockoutStatus,
      maxAttempts = VipAndPresenceRepository.MAX_ADMIN_LOGIN_ATTEMPTS,
      rgbSweepBrush = rgbSweepBrush,
      rgbAngle = rgbAngle,
      onClearError = viewModel::clearAdminOnlineLoginError,
      onSubmitOnlineLogin = viewModel::loginAdminWithOnlineCredentials,
      onGoogleLoginClick = {
        viewModel.onGoogleAdminLoginClicked(activity ?: context, credentialManager)
      },
      onBrowserLoginClick = {
        viewModel.onBrowserAdminLoginClicked(activity ?: context)
      },
      onDismiss = viewModel::dismissAdminLoginDialog,
    )
  }

  state.nonAdminDeniedEmail?.let { deniedEmail ->
    AlertDialog(
      onDismissRequest = viewModel::dismissNonAdminDialog,
      containerColor = MaterialTheme.colorScheme.surface,
      titleContentColor = SignalCrimson,
      textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
      icon = {
        Icon(
          imageVector = AppIcons.Block,
          contentDescription = null,
          tint = SignalCrimson,
          modifier = Modifier.size(30.dp),
        )
      },
      title = {
        Text(
          text = stringResource(R.string.non_admin_title),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = stringResource(R.string.non_admin_message),
            style = MaterialTheme.typography.bodyMedium,
          )
          Surface(
            color = SignalCrimson.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.4f)),
          ) {
            Text(
              text = deniedEmail,
              fontFamily = JetBrainsMonoFamily,
              fontSize = 11.5.sp,
              color = SignalCrimson,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = viewModel::dismissNonAdminDialog,
          colors = ButtonDefaults.buttonColors(
            containerColor = SignalCrimson,
            contentColor = Color.White,
          ),
        ) {
          Text(stringResource(R.string.non_admin_ok))
        }
      },
    )
  }

  if (state.showAuthCancelledDialog) {
    AlertDialog(
      onDismissRequest = viewModel::dismissAuthCancelledDialog,
      containerColor = MaterialTheme.colorScheme.surface,
      title = {
        Text(
          text = stringResource(R.string.auth_retry_title),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = ElectricCyan,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = stringResource(R.string.auth_retry_message),
            style = MaterialTheme.typography.bodyMedium,
          )
          if (!state.authCancelledDiagnostic.isNullOrBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = RoundedCornerShape(8.dp),
              border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
              Text(
                text = state.authCancelledDiagnostic.orEmpty(),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              )
            }
          }
          Button(
            onClick = {
              viewModel.dismissAuthCancelledDialog()
              viewModel.onBrowserAdminLoginClicked(activity ?: context)
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = OnRoyalGold,
            ),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(44.dp)
              .testTag("auth_browser_login_button"),
          ) {
            Text(
              text = stringResource(R.string.auth_browser_login_button),
              fontWeight = FontWeight.Bold,
            )
          }
        }
      },
      confirmButton = {
        OutlinedButton(
          onClick = {
            viewModel.dismissAuthCancelledDialog()
            viewModel.onGoogleAdminLoginClicked(activity ?: context, credentialManager)
          },
          border = BorderStroke(1.dp, ElectricCyan),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
          modifier = Modifier.testTag("auth_retry_button"),
        ) {
          Text(stringResource(R.string.auth_retry_button))
        }
      },
      dismissButton = {
        TextButton(onClick = viewModel::dismissAuthCancelledDialog) {
          Text(stringResource(R.string.vip_close_button))
        }
      },
    )
  }

  state.adminAuthError?.let { errMsg ->
    AlertDialog(
      onDismissRequest = viewModel::dismissAdminAuthError,
      containerColor = MaterialTheme.colorScheme.surface,
      title = { Text(stringResource(R.string.auth_error_title)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(errMsg, style = MaterialTheme.typography.bodyMedium)
          Button(
            onClick = {
              viewModel.dismissAdminAuthError()
              viewModel.onBrowserAdminLoginClicked(activity ?: context)
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = OnRoyalGold,
            ),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(44.dp),
          ) {
            Text(
              text = stringResource(R.string.auth_browser_login_button),
              fontWeight = FontWeight.Bold,
            )
          }
        }
      },
      confirmButton = {
        OutlinedButton(
          onClick = {
            viewModel.dismissAdminAuthError()
            viewModel.onGoogleAdminLoginClicked(activity ?: context, credentialManager)
          },
          border = BorderStroke(1.dp, ElectricCyan),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
        ) {
          Text(stringResource(R.string.auth_retry_button))
        }
      },
      dismissButton = {
        TextButton(onClick = viewModel::dismissAdminAuthError) {
          Text(stringResource(R.string.vip_close_button))
        }
      },
    )
  }

  if (state.showAdminDialog && state.vipState.isAdmin) {
    AdminControlCenterScreen(
      vipState = state.vipState,
      adminUsers = state.adminUsers,
      usersLastSyncedMs = state.usersLastSyncedMs,
      adminKeys = state.adminKeys,
      adminBlockedDevices = state.adminBlockedDevices,
      adminLockouts = state.adminLockouts,
      adminTamperAlerts = state.adminTamperAlerts,
      globalConfig = state.globalConfig,
      vipFreePost = state.vipFreePost,
      isAdminSyncing = state.isAdminSyncing,
      adminNotice = state.adminNotice,
      isPasswordChanging = state.isAdminPasswordChanging,
      passwordChangeError = state.adminPasswordChangeError,
      passwordChangeSuccess = state.adminPasswordChangeSuccess,
      vaultSecretsStatus = state.vaultSecretsStatus,
      isVaultSecretsSaving = state.isVaultSecretsSaving,
      vaultSecretsError = state.vaultSecretsError,
      vaultSecretsSuccess = state.vaultSecretsSuccess,
      vercelAdminSecrets = state.vercelAdminSecrets,
      vercelVerifyInProgress = state.vercelVerifyInProgress,
      vercelVerifyMessage = state.vercelVerifyMessage,
      vercelVerifyOk = state.vercelVerifyOk,
      currentSigningCertSha256 = state.currentSigningCertSha256,
      pyLockState = state.pyLockToolState,
      rgbSweepBrush = rgbSweepBrush,
      onClearNotice = viewModel::clearAdminNotice,
      onClearPasswordMessages = viewModel::clearAdminPasswordChangeMessages,
      onChangeOnlinePassword = viewModel::changeAdminOnlinePassword,
      onSaveVaultPasswords = viewModel::saveAdminVaultPasswords,
      onVerifyVercelEndpoint = viewModel::verifyAndPinVercelEndpoint,
      onSaveVercelDraft = viewModel::saveVercelSetupDraft,
      onResetVercelToBuiltinPassport = viewModel::resetVercelToBuiltinPassport,
      onClearVercelVerifyMessages = viewModel::clearVercelVerifyMessages,
      onPinCurrentApkSignature = viewModel::pinCurrentApkSignature,
      onClearPinnedSignatures = viewModel::clearPinnedApkSignatures,
      onClearVaultSecretMessages = viewModel::clearAdminVaultSecretMessages,
      onPickPyLockUri = viewModel::onScriptUriPickedForPyLock,
      onEncryptPyLockScript = viewModel::encryptSelectedScriptWithPyLock,
      onUnlockLockedFile = viewModel::unlockSelectedLockedFile,
      onDirectDownloadPyLock = viewModel::downloadLockedPyScriptToDownloads,
      onClearPyLockTool = viewModel::clearPyLockTool,
      onClearPyLockMessages = viewModel::clearPyLockMessages,
      onSignOutAdmin = { viewModel.signOutAdmin(credentialManager) },
      onRefreshKeys = viewModel::adminRefreshKeys,
      onForceSyncUsers = viewModel::adminForceSyncUsers,
      onCreateKey = viewModel::adminCreateKey,
      onBulkCreateKeys = viewModel::adminBulkCreateKeys,
      onToggleKey = viewModel::adminToggleKey,
      onExtendKeyHours = viewModel::adminExtendKeyHours,
      onIncreaseKeySlots = viewModel::adminIncreaseKeySlots,
      onDeleteKey = viewModel::adminDeleteKey,
      onRevokeVipKey = viewModel::adminRevokeVipKey,
      onShowNotice = viewModel::showAdminNotice,
      onPublishVipFreePost = viewModel::adminPublishVipFreePost,
      onBlockDevice = viewModel::adminBlockDevice,
      onUnblockDevice = viewModel::adminUnblockDevice,
      onUnlockAdminLockout = viewModel::adminUnlockLockout,
      onMarkTamperAlertRead = viewModel::markTamperAlertRead,
      onDeleteTamperAlert = viewModel::dismissTamperAlert,
      onUpdateGlobalConfig = viewModel::adminUpdateGlobalConfig,
      onResetGlobalConfig = viewModel::adminResetGlobalConfig,
      onBack = viewModel::closeAdminDialog,
    )
    return
  }

  Box(modifier = Modifier.fillMaxSize()) {
  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = if (isVip) ImperialObsidian else MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = if (isVip) {
              listOf(
                Color(0xFF0C0903),
                Color(0xFF060811),
                Color(0xFF0B0704),
              )
            } else {
              listOf(
                Color(0xFF050812),
                Color(0xFF060A16),
                Color(0xFF04070E),
              )
            },
          ),
        ),
    ) {
      Image(
        painter = painterResource(R.drawable.img_vip_sovereign_backdrop_1796487892392),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .alpha(if (isVip) 0.56f else 0.42f),
      )

      // Subtle atmospheric dark veil so terminal & badges stay crisp against gold filigree
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                Color(0xCC050811),
                Color(0xA6050810),
                Color(0xD904070E),
              ),
            ),
          ),
      )

      val effOrbBreath = (orbBreath * lightingMultiplier).coerceIn(0f, 0.38f)
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.radialGradient(
              colors = if (isVip) {
                listOf(
                  RoyalGold.copy(alpha = effOrbBreath * 1.35f),
                  RoyalAmber.copy(alpha = effOrbBreath * 0.65f),
                  Color.Transparent,
                )
              } else {
                listOf(
                  ElectricCyan.copy(alpha = effOrbBreath * 0.9f),
                  ChampagneGold.copy(alpha = effOrbBreath * 0.35f),
                  Color.Transparent,
                )
              },
              center = Offset(180f, 160f),
              radius = 980f,
            ),
          )
          .background(
            Brush.radialGradient(
              colors = if (isVip) {
                listOf(
                  ElectricCyan.copy(alpha = effOrbBreath * 0.72f),
                  NeonEmerald.copy(alpha = effOrbBreath * 0.65f),
                  CyberViolet.copy(alpha = effOrbBreath * 0.48f),
                  Color.Transparent,
                )
              } else {
                listOf(
                  NeonEmerald.copy(alpha = effOrbBreath * 0.55f),
                  CyberViolet.copy(alpha = effOrbBreath * 0.45f),
                  Color.Transparent,
                )
              },
              center = Offset(900f, 1600f),
              radius = 1150f,
            ),
          )
          .padding(innerPadding),
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .align(Alignment.TopCenter)
            .padding(horizontal = 8.dp, vertical = 5.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          val isDeviceBlocked = state.vipState.isBlocked && !state.vipState.isAdmin
          val isLockedForMaintenance = state.globalConfig.maintenanceMode && !state.vipState.isAdmin
          val launchBlocked = isDeviceBlocked || isLockedForMaintenance
          val requiresVipGate = state.globalConfig.vipOnlyLaunch && !isVip && !state.vipState.isAdmin
          val isInputLocked = state.globalConfig.terminalInputLocked && !state.vipState.isAdmin
          val allowFloat = state.globalConfig.allowFloatingWindow || state.vipState.isAdmin

          CyberHeaderStrip(
            state = state,
            neonBrush = neonEdgeBrush,
            rgbSweepBrush = rgbSweepBrush,
            rgbAngle = rgbAngle,
            lightingMultiplier = lightingMultiplier,
            onVipClick = {
              viewModel.onVipDialogOpened()
              showVipDialog = true
            },
            onLoginOrAdminClick = viewModel::onHeaderLoginClicked,
          )

          AnimatedVisibility(visible = state.globalConfig.announcement.isNotBlank()) {
            val bannerColor = when (state.globalConfig.bannerAccent.uppercase()) {
              "CYAN" -> ElectricCyan
              "EMERALD" -> NeonEmerald
              "CRIMSON" -> SignalCrimson
              else -> RoyalGold
            }
            val bannerTextColor = when (state.globalConfig.bannerAccent.uppercase()) {
              "CYAN" -> ElectricCyan
              "EMERALD" -> NeonEmerald
              "CRIMSON" -> SignalCrimson
              else -> ImperialGoldBright
            }
            Surface(
              color = bannerColor.copy(alpha = 0.14f),
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.48f)),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("global_announcement_banner"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = AppIcons.Campaign,
                  contentDescription = null,
                  tint = bannerColor,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = state.globalConfig.announcement,
                  style = MaterialTheme.typography.labelSmall,
                  color = bannerTextColor,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          AnimatedVisibility(visible = isDeviceBlocked) {
            Surface(
              color = SignalCrimson.copy(alpha = 0.16f),
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.2.dp, SignalCrimson.copy(alpha = 0.65f)),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("device_blocked_banner"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
              ) {
                Icon(
                  imageVector = AppIcons.Block,
                  contentDescription = null,
                  tint = SignalCrimson,
                  modifier = Modifier.size(16.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.device_blocked_title),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = SignalCrimson,
                  )
                  Text(
                    text = state.vipState.blockReason.ifBlank { stringResource(R.string.device_blocked_subtitle) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (state.globalConfig.supportUrl.isNotBlank()) {
                  OutlinedButton(
                    onClick = { openSafeExternalUrl(state.globalConfig.supportUrl) },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ElectricCyan),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp),
                  ) {
                    Text("Support", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }

          AnimatedVisibility(visible = isLockedForMaintenance && !isDeviceBlocked) {
            Surface(
              color = SignalCrimson.copy(alpha = 0.14f),
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
              ) {
                Icon(
                  imageVector = AppIcons.WarningAmber,
                  contentDescription = null,
                  tint = SignalCrimson,
                  modifier = Modifier.size(16.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.maintenance_title),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = SignalCrimson,
                  )
                  Text(
                    text = state.globalConfig.maintenanceMessage.ifBlank { stringResource(R.string.maintenance_subtitle) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (state.globalConfig.supportUrl.isNotBlank()) {
                  OutlinedButton(
                    onClick = { openSafeExternalUrl(state.globalConfig.supportUrl) },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ElectricCyan),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp),
                  ) {
                    Text("Support", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }

          AnimatedVisibility(visible = isVip) {
            VipUltraCommandDeck(
              remainingSeconds = state.vipState.remainingSeconds,
              activeKey = state.vipState.activeKey,
              isRunningOrInstalling = state.isRunningOrInstalling,
              isInputLocked = isInputLocked,
              showQuickMacros = state.globalConfig.showQuickMacros,
              allowFloatingWindow = allowFloat,
              vipWingsEnabled = state.globalConfig.vipWingsEnabled,
              macro1Label = state.globalConfig.macro1Label,
              macro1Command = state.globalConfig.macro1Command,
              macro2Label = state.globalConfig.macro2Label,
              macro2Command = state.globalConfig.macro2Command,
              neonBrush = neonEdgeBrush,
              onQuickInput = viewModel::sendQuickInput,
              onClearConsole = viewModel::clearConsole,
              onFloatClick = onFloatingButtonClick,
            )
          }

          CyberTerminalStage(
            lines = state.terminalLines,
            status = state.runnerStatus,
            isVip = isVip,
            terminalFontSizeSp = state.globalConfig.terminalFontSizeSp.coerceIn(8, 16),
            terminalLineSpacing = state.globalConfig.terminalLineSpacing,
            showLineNumbers = state.globalConfig.showLineNumbers,
            terminalWordWrap = state.globalConfig.terminalWordWrap,
            showCopyLogBtn = state.globalConfig.showCopyLogBtn,
            confirmDeleteAccount = state.globalConfig.confirmDeleteAccount,
            autoScrollTerminal = state.globalConfig.autoScrollTerminal,
            autoClearTopLogs = state.globalConfig.autoClearTopLogs,
            allowFloatingWindow = allowFloat,
            showDeleteAccountBtn = state.globalConfig.showDeleteAccountBtn,
            lightingMultiplier = lightingMultiplier,
            neonBrush = neonEdgeBrush,
            rgbSweepBrush = rgbSweepBrush,
            rgbAngle = rgbAngle,
            imeBottomPx = imeBottomPx,
            isOverlayVisible = state.isOverlayVisible,
            hasOverlayPermission = state.hasOverlayPermission,
            onToggleFloating = onFloatingButtonClick,
            onDeleteAccounts = viewModel::deleteAccounts,
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
          )

          NeonPillActionRow(
            state = state,
            isVip = isVip,
            launchBlocked = launchBlocked,
            neonBrush = neonEdgeBrush,
            onStart = {
              if (requiresVipGate) {
                viewModel.onVipDialogOpened()
                showVipDialog = true
              } else {
                startWithPermissions()
              }
            },
            onStop = viewModel::stopSession,
            onRestart = {
              if (requiresVipGate) {
                viewModel.onVipDialogOpened()
                showVipDialog = true
              } else {
                viewModel.restartSession()
              }
            },
          )

          CyberCommandDock(
            value = state.commandInput,
            isRunningOrInstalling = state.isRunningOrInstalling,
            isVip = isVip,
            isInputLocked = isInputLocked,
            neonBrush = neonEdgeBrush,
            onValueChange = viewModel::onCommandInputChange,
            onSend = viewModel::sendCurrentCommand,
          )
        }
      }
    }
  }

  ModuleInstallWingsOverlay(
    status = state.packageInstallStatus,
    progressFraction = state.packageProgressFraction,
    progressText = state.packageProgressText,
    errorDetail = state.packageErrorDetail,
    isVip = isVip,
    neonEdgeBrush = neonEdgeBrush,
    rgbSweepBrush = rgbSweepBrush,
    rgbAngle = rgbAngle,
    onRetry = viewModel::retryPackageBootstrap,
  )

  VipUnlockCelebrationOverlay(
    keyId = state.vipUnlockCelebrationKey,
    durationLabel = state.vipUnlockCelebrationDuration,
    rgbSweepBrush = rgbSweepBrush,
    onDismiss = viewModel::dismissVipUnlockCelebration,
  )
  }
}

@Composable
private fun ModuleInstallWingsOverlay(
  status: PackageInstallStatus,
  progressFraction: Float,
  progressText: String,
  errorDetail: String,
  isVip: Boolean,
  neonEdgeBrush: Brush,
  rgbSweepBrush: Brush,
  rgbAngle: Float,
  onRetry: () -> Unit,
) {
  val visible = status == PackageInstallStatus.CHECKING ||
    status == PackageInstallStatus.INSTALLING ||
    status == PackageInstallStatus.ERROR
  val isError = status == PackageInstallStatus.ERROR
  val targetProgress = if (status == PackageInstallStatus.CHECKING) 0.08f else progressFraction.coerceIn(0.04f, 1f)
  val animatedProgress by animateFloatAsState(
    targetValue = targetProgress,
    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
    label = "moduleInstallProgress",
  )
  val pct = (animatedProgress * 100f).toInt().coerceIn(0, 100)
  val accentColor = if (isError) SignalCrimson else if (isVip) ImperialGoldBright else ElectricCyan

  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(260)),
    exit = fadeOut(tween(340)),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0xEB040710))
        .background(
          Brush.radialGradient(
            colors = listOf(
              accentColor.copy(alpha = 0.20f),
              CyberViolet.copy(alpha = 0.14f),
              Color.Transparent,
            ),
            radius = 960f,
          ),
        )
        .clickable(enabled = true, onClick = {})
        .padding(horizontal = 22.dp, vertical = 20.dp),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        color = Color(0xFF0A101E),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(
          width = 1.8.dp,
          brush = if (isError) SolidColor(SignalCrimson.copy(alpha = 0.78f)) else neonEdgeBrush,
        ),
        shadowElevation = 22.dp,
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 420.dp)
          .testTag("package_install_banner"),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  accentColor.copy(alpha = 0.12f),
                  Color.Transparent,
                  CyberViolet.copy(alpha = 0.08f),
                ),
              ),
            )
            .padding(horizontal = 20.dp, vertical = 22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            color = accentColor.copy(alpha = 0.15f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
          ) {
            Text(
              text = stringResource(R.string.pkg_overlay_badge),
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp,
                fontSize = 10.sp,
              ),
              color = accentColor,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
          }

          VipAnimatedWingsCrest(
            isVipActive = !isError,
            wingsEnabled = true,
            rgbSweepBrush = rgbSweepBrush,
            rgbAngle = rgbAngle,
          )

          Text(
            text = if (isError) {
              stringResource(R.string.pkg_overlay_error_title)
            } else {
              stringResource(R.string.pkg_overlay_title)
            },
            style = MaterialTheme.typography.titleMedium.copy(
              fontWeight = FontWeight.ExtraBold,
              fontSize = 17.sp,
            ),
            color = if (isError) SignalCrimson else Color(0xFFF8FAFC),
            textAlign = TextAlign.Center,
          )

          Text(
            text = if (isError) {
              errorDetail.ifBlank { "Please check your internet connection and try again." }
            } else {
              stringResource(R.string.pkg_overlay_subtitle)
            },
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = Color(0xFFB6C4DB),
            textAlign = TextAlign.Center,
          )

          if (!isError) {
            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = progressText.ifBlank { stringResource(R.string.pkg_installing_title) },
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Medium,
                  color = ElectricCyan,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                  color = NeonEmerald.copy(alpha = 0.16f),
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(0.9.dp, NeonEmerald.copy(alpha = 0.6f)),
                ) {
                  Text(
                    text = "$pct%",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = NeonEmerald,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }

              LinearProgressIndicator(
                progress = { animatedProgress },
                color = if (isVip) ImperialGoldBright else ElectricCyan,
                trackColor = accentColor.copy(alpha = 0.16f),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(7.dp)
                  .clip(RoundedCornerShape(999.dp)),
              )
            }
          } else {
            OutlinedButton(
              onClick = onRetry,
              shape = RoundedCornerShape(999.dp),
              border = BorderStroke(1.3.dp, NeonEmerald),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("package_retry_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.pkg_installing_retry),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PermanentCrackLockScreen(
  reason: String,
  deviceShieldId: String,
) {
  BackHandler {}
  Scaffold(
    modifier = Modifier
      .fillMaxSize()
      .testTag("permanent_crack_lock_screen"),
    containerColor = Color(0xFF0A0306),
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              Color(0xFF19040B),
              Color(0xFF0B0205),
              Color(0xFF16040A),
            ),
          ),
        )
        .padding(innerPadding)
        .padding(horizontal = 24.dp, vertical = 20.dp),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        color = Color(0xFF16080D),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.6.dp, SignalCrimson.copy(alpha = 0.8f)),
        shadowElevation = 18.dp,
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 460.dp),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 22.dp, vertical = 26.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Surface(
            color = SignalCrimson.copy(alpha = 0.16f),
            shape = CircleShape,
            border = BorderStroke(1.4.dp, SignalCrimson.copy(alpha = 0.7f)),
            modifier = Modifier.size(68.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = AppIcons.GppBad,
                contentDescription = null,
                tint = SignalCrimson,
                modifier = Modifier.size(36.dp),
              )
            }
          }

          Surface(
            color = SignalCrimson.copy(alpha = 0.18f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(0.9.dp, SignalCrimson.copy(alpha = 0.65f)),
          ) {
            Text(
              text = stringResource(R.string.crack_lock_badge),
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
              ),
              color = SignalCrimson,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
          }

          Text(
            text = stringResource(R.string.crack_lock_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = Color(0xFFFFE4EA),
            textAlign = TextAlign.Center,
          )

          Text(
            text = stringResource(R.string.crack_lock_message),
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFF3C5CE),
            textAlign = TextAlign.Center,
          )

          Surface(
            color = Color(0xFF210A11),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(0.9.dp, SignalCrimson.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "DETECTION: $reason",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = SignalCrimson,
              )
              if (deviceShieldId.isNotBlank()) {
                Text(
                  text = "DEVICE ID: ${deviceShieldId.take(16).uppercase()}",
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 10.sp,
                  color = Color(0xFFD998A6),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FixedCornerFloatLauncher(
  isVip: Boolean,
  isOverlayVisible: Boolean,
  hasOverlayPermission: Boolean,
  rgbSweepBrush: Brush,
  rgbAngle: Float,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val cdFloating = stringResource(R.string.cd_floating_toggle)
  val dotColor = when {
    isOverlayVisible -> NeonEmerald
    isVip -> ImperialGoldBright
    hasOverlayPermission -> Color(0xFFFFB24A)
    else -> SignalAmber
  }
  val phase = (rgbAngle % 360f) / 360f

  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = Color(0xFF080D16),
    shadowElevation = if (isVip) 18.dp else 12.dp,
    modifier = modifier
      .size(48.dp)
      .semantics { contentDescription = cdFloating }
      .drawBehind {
        val radius = (size.minDimension / 2f) - 2.2.dp.toPx()
        if (radius > 0f) {
          if (isVip) {
            drawCircle(
              brush = Brush.radialGradient(
                colors = listOf(RoyalGold.copy(alpha = 0.36f), Color.Transparent),
                center = center,
                radius = radius + 6.dp.toPx(),
              ),
              radius = radius + 6.dp.toPx(),
            )
          }
          rotate(degrees = rgbAngle, pivot = center) {
            drawCircle(
              brush = rgbSweepBrush,
              radius = radius,
              style = Stroke(width = if (isVip) 8.dp.toPx() else 5.5.dp.toPx()),
              alpha = if (isVip) 0.52f else 0.32f,
            )
            drawCircle(
              brush = rgbSweepBrush,
              radius = radius,
              style = Stroke(width = if (isVip) 3.4.dp.toPx() else 2.6.dp.toPx()),
            )
          }
          val innerR = (radius - 2.1.dp.toPx()).coerceAtLeast(1f)
          drawCircle(
            brush = Brush.verticalGradient(
              colors = listOf(Color(0xFF141D2E), Color(0xFF070B13)),
            ),
            radius = innerR,
          )
          // Specular upper glass dome reflection
          drawCircle(
            brush = Brush.verticalGradient(
              colors = listOf(
                Color.White.copy(alpha = 0.16f),
                Color.Transparent,
                Color.Transparent,
              ),
            ),
            radius = innerR - 1.dp.toPx(),
          )
          drawCircle(
            color = if (isVip) GoldSpecularBorder else Color(0x38FFFFFF),
            radius = innerR,
            style = Stroke(width = 1.dp.toPx()),
          )
          if (isVip) {
            val dropY = size.height * 0.78f + phase * 6.dp.toPx()
            val dropAlpha = (1f - phase).coerceIn(0f, 0.85f)
            drawCircle(
              color = ImperialGoldBright.copy(alpha = dropAlpha),
              radius = 1.6.dp.toPx(),
              center = Offset(center.x - 6.dp.toPx(), dropY),
            )
          }
        }
      }
      .testTag("floating_toggle_button"),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.fillMaxSize(),
    ) {
      Text(
        text = "A9X",
        color = if (isVip) ChampagneGold else Color(0xFFF3F7FC),
        fontSize = 11.5.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.6.sp,
        maxLines = 1,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Box(
        modifier = Modifier
          .size(if (isVip) 6.5.dp else 5.5.dp)
          .clip(CircleShape)
          .background(dotColor),
      )
    }
  }
}

@Composable
private fun CyberHeaderStrip(
  state: PyRunnerUiState,
  neonBrush: Brush,
  rgbSweepBrush: Brush,
  rgbAngle: Float,
  lightingMultiplier: Float,
  onVipClick: () -> Unit,
  onLoginOrAdminClick: () -> Unit,
) {
  val isVip = state.vipState.vipActive
  val isAdmin = state.vipState.isAdmin
  val cfg = state.globalConfig
  val statusColor = when (state.runnerStatus) {
    RunnerStatus.IDLE -> if (isVip) RoyalGold else ElectricCyan
    RunnerStatus.INSTALLING -> SignalAmber
    RunnerStatus.RUNNING -> NeonEmerald
    RunnerStatus.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
    RunnerStatus.ERROR -> SignalCrimson
  }

  val statusLabel = when (state.runnerStatus) {
    RunnerStatus.IDLE -> stringResource(R.string.status_idle)
    RunnerStatus.INSTALLING -> stringResource(R.string.status_installing)
    RunnerStatus.RUNNING -> stringResource(R.string.status_running)
    RunnerStatus.STOPPED -> stringResource(R.string.status_stopped)
    RunnerStatus.ERROR -> stringResource(R.string.status_error)
  }

  val pulseTransition = rememberInfiniteTransition(label = "statusPulse")
  val pulseAlpha by pulseTransition.animateFloat(
    initialValue = 1f,
    targetValue = 0.25f,
    animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
    label = "pulseAlpha",
  )
  val dotAlpha = if (state.isRunningOrInstalling) pulseAlpha else 1f
  val avatarSize = if (cfg.compactHeaderMode) 24.dp else 28.dp
  val headerVPad = if (cfg.compactHeaderMode) 1.dp else 2.dp

  Surface(
    color = if (isVip) ObsidianGoldGlass else ObsidianFrost,
    shape = RoundedCornerShape(14.dp),
    shadowElevation = if (isVip) 14.dp else 8.dp,
    modifier = Modifier
      .fillMaxWidth()
      .border(if (isVip) 1.7.dp else 1.1.dp, neonBrush, RoundedCornerShape(14.dp)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            colors = if (isVip) {
              listOf(
                RoyalGold.copy(alpha = 0.14f),
                DeepGoldSurface.copy(alpha = 0.52f),
                Color(0xFF0A0803),
              )
            } else {
              listOf(
                GlassTopSpecular.copy(alpha = 0.08f),
                SovereignPanelBase.copy(alpha = 0.86f),
                Color(0xFF060A14),
              )
            },
          ),
        )
        .padding(start = 9.dp, end = 6.dp, top = headerVPad + 2.dp, bottom = headerVPad + 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        Box(
          modifier = Modifier
            .size(avatarSize + 2.dp)
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                colors = listOf(
                  (if (isVip) RoyalGold else statusColor).copy(alpha = 0.25f),
                  Color.Transparent,
                ),
              ),
              CircleShape,
            )
            .border(1.5.dp, if (isVip) ImperialGoldBright else statusColor, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Image(
            painter = painterResource(R.drawable.app_icon_fg_1795872182028),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
        Spacer(modifier = Modifier.width(7.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Text(
              text = cfg.appTitleOverride.ifBlank { stringResource(R.string.app_name) },
              style = MaterialTheme.typography.titleMedium.copy(
                fontSize = if (cfg.compactHeaderMode) 11.5.sp else 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
              ),
              color = if (isVip) ChampagneGold else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (isVip) {
              Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.9.dp, ImperialGoldBright.copy(alpha = 0.85f)),
              ) {
                Text(
                  text = stringResource(R.string.vip_pro_header_tag),
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                  ),
                  color = OnRoyalGold,
                  modifier = Modifier
                    .background(
                      Brush.horizontalGradient(
                        colors = listOf(ImperialGoldBright, RoyalGold),
                      ),
                    )
                    .padding(horizontal = 5.dp, vertical = 1.5.dp),
                )
              }
            }
          }

          if (cfg.appSubtitleOverride.isNotBlank()) {
            Text(
              text = cfg.appSubtitleOverride,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
              color = if (isVip) RoyalGold else ElectricCyan,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(3.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Surface(
          onClick = onLoginOrAdminClick,
          enabled = !state.isAdminAuthInProgress,
          shape = RoundedCornerShape(999.dp),
          color = if (isAdmin) NeonEmerald.copy(alpha = 0.16f) else Color(0xFF141E36),
          border = BorderStroke(
            1.dp,
            if (isAdmin) NeonEmerald.copy(alpha = 0.78f) else ElectricCyan.copy(alpha = 0.58f),
          ),
          modifier = Modifier.testTag("header_login_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.5.dp),
          ) {
            if (state.isAdminAuthInProgress) {
              CircularProgressIndicator(
                modifier = Modifier.size(10.dp),
                strokeWidth = 1.6.dp,
                color = ElectricCyan,
              )
            } else {
              Icon(
                imageVector = if (isAdmin) AppIcons.AdminPanelSettings else AppIcons.Login,
                contentDescription = stringResource(
                  if (isAdmin) R.string.cd_admin_panel else R.string.cd_admin_login,
                ),
                tint = if (isAdmin) NeonEmerald else ElectricCyan,
                modifier = Modifier.size(11.dp),
              )
            }
            Text(
              text = stringResource(if (isAdmin) R.string.header_admin_button else R.string.header_login_button),
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
              ),
              color = if (isAdmin) NeonEmerald else ElectricCyan,
              maxLines = 1,
            )
          }
        }

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onVipClick)
            .testTag("vip_button"),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(36.dp)
              .clip(CircleShape)
              .background(
                Brush.verticalGradient(
                  colors = if (isVip) {
                    listOf(RoyalGold.copy(alpha = 0.35f), DeepGoldSurface.copy(alpha = 0.96f))
                  } else {
                    listOf(Color(0xFF281D08), Color(0xFF120E06))
                  },
                ),
                CircleShape,
              )
              .drawBehind {
                val outerR = (size.minDimension / 2f) - 1.4.dp.toPx()
                val innerR = (outerR - 3.6.dp.toPx()).coerceAtLeast(1f)
                if (lightingMultiplier <= 0f) {
                  drawCircle(
                    color = if (isVip) RoyalGold else ChampagneGold.copy(alpha = 0.65f),
                    radius = outerR,
                    style = Stroke(width = 1.7.dp.toPx()),
                  )
                } else {
                  rotate(degrees = rgbAngle, pivot = center) {
                    drawCircle(
                      brush = rgbSweepBrush,
                      radius = outerR,
                      style = Stroke(width = 4.6.dp.toPx()),
                      alpha = ((if (isVip) 0.52f else 0.34f) * lightingMultiplier).coerceIn(0f, 0.85f),
                    )
                    drawCircle(
                      brush = rgbSweepBrush,
                      radius = outerR,
                      style = Stroke(width = 1.9.dp.toPx()),
                    )
                    drawCircle(
                      brush = rgbSweepBrush,
                      radius = innerR,
                      style = Stroke(width = 3.8.dp.toPx()),
                      alpha = (0.28f * lightingMultiplier).coerceIn(0f, 0.72f),
                    )
                  }
                }
              },
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                imageVector = AppIcons.WorkspacePremium,
                contentDescription = stringResource(R.string.cd_vip),
                tint = if (isVip) ChampagneGold else RoyalGold,
                modifier = Modifier.size(11.5.dp),
              )
              Text(
                text = if (isVip) "PRO" else stringResource(R.string.vip_button),
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 7.5.sp,
                  lineHeight = 8.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.5.sp,
                ),
                color = if (isVip) ChampagneGold else ImperialGoldBright,
                maxLines = 1,
              )
            }
          }
        }

        Surface(
          color = statusColor.copy(alpha = 0.14f),
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, statusColor.copy(alpha = 0.50f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.5.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(5.5.dp)
                .alpha(dotAlpha)
                .clip(CircleShape)
                .background(statusColor),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (state.elapsedSeconds > 0L && state.isRunningOrInstalling) {
                "$statusLabel · ${formatDuration(state.elapsedSeconds)}"
              } else {
                statusLabel
              },
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
              color = statusColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun VipUltraCommandDeck(
  remainingSeconds: Long,
  activeKey: String,
  isRunningOrInstalling: Boolean,
  isInputLocked: Boolean,
  showQuickMacros: Boolean,
  allowFloatingWindow: Boolean,
  vipWingsEnabled: Boolean,
  macro1Label: String,
  macro1Command: String,
  macro2Label: String,
  macro2Command: String,
  neonBrush: Brush,
  onQuickInput: (String) -> Unit,
  onClearConsole: () -> Unit,
  onFloatClick: () -> Unit,
) {
  Surface(
    color = ObsidianGoldGlass,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.6.dp, neonBrush),
    shadowElevation = 12.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("vip_command_deck"),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Image(
        painter = painterResource(R.drawable.img_vip_lounge_card_1796487891749),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .matchParentSize()
          .alpha(0.32f),
      )
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            Brush.horizontalGradient(
              colors = listOf(
                RoyalGold.copy(alpha = 0.10f),
                Color.Transparent,
                ElectricCyan.copy(alpha = 0.06f),
              ),
            ),
          )
          .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.weight(1f),
        ) {
          if (vipWingsEnabled) {
            VipMiniWingFlourish(isLeft = true)
          }
          Icon(
            imageVector = AppIcons.WorkspacePremium,
            contentDescription = null,
            tint = ImperialGoldBright,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "VIP ENGINE · $activeKey",
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = RoyalGold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (vipWingsEnabled) {
            VipMiniWingFlourish(isLeft = false)
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = AppIcons.Shield,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(12.dp),
          )
          Surface(
            color = NeonEmerald.copy(alpha = 0.16f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(0.8.dp, NeonEmerald.copy(alpha = 0.5f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = AppIcons.Timer,
                contentDescription = null,
                tint = NeonEmerald,
                modifier = Modifier.size(11.dp),
              )
              Text(
                text = formatVipCountdown(remainingSeconds),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = NeonEmerald,
              )
            }
          }
        }
      }

      if (showQuickMacros) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          VipMacroPill(
            label = macro1Label.ifBlank { "Input 1" },
            enabled = isRunningOrInstalling && !isInputLocked,
            onClick = { onQuickInput(macro1Command.ifBlank { "1" }) },
          )
          VipMacroPill(
            label = macro2Label.ifBlank { "Input 2" },
            enabled = isRunningOrInstalling && !isInputLocked,
            onClick = { onQuickInput(macro2Command.ifBlank { "2" }) },
          )
          VipMacroPill(
            label = stringResource(R.string.quick_enter),
            icon = AppIcons.KeyboardReturn,
            enabled = isRunningOrInstalling && !isInputLocked,
            onClick = { onQuickInput("") },
          )
          VipMacroPill(
            label = stringResource(R.string.quick_clear),
            icon = AppIcons.CleaningServices,
            enabled = true,
            onClick = onClearConsole,
          )
          if (allowFloatingWindow) {
            VipMacroPill(
              label = stringResource(R.string.floating_window),
              icon = AppIcons.PictureInPictureAlt,
              enabled = true,
              onClick = onFloatClick,
            )
          }
        }
      }
      }
    }
  }
}

@Composable
private fun VipMacroPill(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(999.dp),
    color = if (enabled) RoyalGold.copy(alpha = 0.16f) else RoyalGold.copy(alpha = 0.06f),
    border = BorderStroke(
      1.dp,
      if (enabled) RoyalGold.copy(alpha = 0.55f) else RoyalGold.copy(alpha = 0.2f),
    ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (enabled) RoyalGold else RoyalGold.copy(alpha = 0.4f),
          modifier = Modifier.size(11.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
          fontWeight = FontWeight.Bold,
          fontSize = 9.5.sp,
        ),
        color = if (enabled) ImperialGoldBright else RoyalGold.copy(alpha = 0.4f),
      )
    }
  }
}

@Composable
private fun NeonPillActionRow(
  state: PyRunnerUiState,
  isVip: Boolean,
  launchBlocked: Boolean,
  neonBrush: Brush,
  onStart: () -> Unit,
  onStop: () -> Unit,
  onRestart: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(7.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val startAccent = if (isVip) ImperialGoldBright else NeonEmerald
    val canStart = !state.isRunningOrInstalling && !launchBlocked
    OutlinedButton(
      onClick = onStart,
      enabled = canStart,
      modifier = Modifier
        .weight(1f)
        .defaultMinSize(minWidth = 1.dp, minHeight = 42.dp)
        .testTag("start_button"),
      shape = RoundedCornerShape(999.dp),
      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
      border = if (canStart && isVip) {
        BorderStroke(1.7.dp, neonBrush)
      } else {
        BorderStroke(
          1.4.dp,
          if (canStart) startAccent else startAccent.copy(alpha = 0.28f),
        )
      },
      colors = ButtonDefaults.outlinedButtonColors(
        containerColor = if (canStart) {
          startAccent.copy(alpha = if (isVip) 0.24f else 0.17f)
        } else {
          startAccent.copy(alpha = 0.05f)
        },
        contentColor = startAccent,
        disabledContentColor = startAccent.copy(alpha = 0.45f),
      ),
    ) {
      Icon(
        imageVector = Icons.Default.PlayArrow,
        contentDescription = stringResource(R.string.cd_start),
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = stringResource(if (isVip) R.string.vip_start_button else R.string.start_button),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold),
        maxLines = 1,
      )
    }

    OutlinedButton(
      onClick = onStop,
      enabled = state.isRunningOrInstalling,
      modifier = Modifier
        .weight(1f)
        .defaultMinSize(minWidth = 1.dp, minHeight = 42.dp)
        .testTag("stop_button"),
      shape = RoundedCornerShape(999.dp),
      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
      border = BorderStroke(
        1.4.dp,
        if (state.isRunningOrInstalling) SignalCrimson else SignalCrimson.copy(alpha = 0.28f),
      ),
      colors = ButtonDefaults.outlinedButtonColors(
        containerColor = if (state.isRunningOrInstalling) {
          SignalCrimson.copy(alpha = 0.20f)
        } else {
          SignalCrimson.copy(alpha = 0.05f)
        },
        contentColor = SignalCrimson,
        disabledContentColor = SignalCrimson.copy(alpha = 0.4f),
      ),
    ) {
      Icon(
        imageVector = AppIcons.Stop,
        contentDescription = stringResource(R.string.cd_stop),
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = stringResource(R.string.stop_button),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold),
        maxLines = 1,
      )
    }

    val restartAccent = if (isVip) ChampagneGold else ElectricCyan
    OutlinedButton(
      onClick = onRestart,
      enabled = !launchBlocked,
      modifier = Modifier
        .weight(1f)
        .defaultMinSize(minWidth = 1.dp, minHeight = 42.dp)
        .testTag("restart_button"),
      shape = RoundedCornerShape(999.dp),
      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
      border = if (!launchBlocked && isVip) {
        BorderStroke(1.7.dp, neonBrush)
      } else {
        BorderStroke(1.4.dp, if (!launchBlocked) restartAccent else restartAccent.copy(alpha = 0.28f))
      },
      colors = ButtonDefaults.outlinedButtonColors(
        containerColor = if (!launchBlocked) restartAccent.copy(alpha = if (isVip) 0.16f else 0.14f) else restartAccent.copy(alpha = 0.05f),
        contentColor = restartAccent,
        disabledContentColor = restartAccent.copy(alpha = 0.45f),
      ),
    ) {
      Icon(
        imageVector = Icons.Default.Refresh,
        contentDescription = stringResource(R.string.cd_restart),
        modifier = Modifier.size(15.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = stringResource(if (isVip) R.string.vip_restart_button else R.string.restart_button),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold),
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun CyberTerminalStage(
  lines: List<TerminalLine>,
  status: RunnerStatus,
  isVip: Boolean,
  terminalFontSizeSp: Int,
  terminalLineSpacing: String,
  showLineNumbers: Boolean,
  terminalWordWrap: Boolean,
  showCopyLogBtn: Boolean,
  confirmDeleteAccount: Boolean,
  autoScrollTerminal: Boolean,
  autoClearTopLogs: Boolean = true,
  allowFloatingWindow: Boolean,
  showDeleteAccountBtn: Boolean,
  lightingMultiplier: Float,
  neonBrush: Brush,
  rgbSweepBrush: Brush,
  rgbAngle: Float,
  imeBottomPx: Int,
  isOverlayVisible: Boolean,
  hasOverlayPermission: Boolean,
  onToggleFloating: () -> Unit,
  onDeleteAccounts: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val listState = rememberLazyListState()
  val hScrollState = rememberScrollState()
  val coroutineScope = rememberCoroutineScope()
  var copiedLogs by remember { mutableStateOf(false) }
  var showDeleteConfirm by remember { mutableStateOf(false) }

  LaunchedEffect(copiedLogs) {
    if (copiedLogs) {
      kotlinx.coroutines.delay(1800L)
      copiedLogs = false
    }
  }

  if (showDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      containerColor = MaterialTheme.colorScheme.surface,
      title = { Text("Delete Account Data?", color = SignalCrimson) },
      text = { Text("This clears the saved accounts file inside the Python workspace.", style = MaterialTheme.typography.bodyMedium) },
      confirmButton = {
        Button(
          onClick = {
            showDeleteConfirm = false
            onDeleteAccounts()
          },
          colors = ButtonDefaults.buttonColors(containerColor = SignalCrimson, contentColor = Color.White),
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
      },
    )
  }

  val isAtBottom by remember {
    derivedStateOf {
      val info = listState.layoutInfo
      val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
      info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 2
    }
  }

  LaunchedEffect(lines.lastOrNull()?.id, lines.lastOrNull()?.rawText?.length, imeBottomPx, autoScrollTerminal) {
    if (autoScrollTerminal && lines.isNotEmpty() && isAtBottom) {
      listState.scrollToItem(lines.lastIndex)
    }
  }

  Surface(
    modifier = modifier
      .then(
        if (isVip && lightingMultiplier > 0f) {
          Modifier.drawBehind {
            val cr = 16.dp.toPx()
            rotate(degrees = rgbAngle, pivot = center) {
              drawRoundRect(
                brush = rgbSweepBrush,
                cornerRadius = CornerRadius(cr, cr),
                style = Stroke(width = 7.dp.toPx()),
                alpha = (0.26f * lightingMultiplier).coerceIn(0f, 0.58f),
              )
            }
          }
        } else {
          Modifier
        },
      )
      .border(if (isVip) 2.dp else 1.4.dp, neonBrush, RoundedCornerShape(16.dp))
      .testTag("terminal_output"),
    color = Color(0xF0050912),
    shadowElevation = 14.dp,
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            if (isVip) {
              Brush.horizontalGradient(
                colors = listOf(
                  Color(0xFF231907),
                  Color(0xFF171422),
                  Color(0xFF231907),
                ),
              )
            } else {
              Brush.horizontalGradient(
                colors = listOf(
                  Color(0xFF0A1120),
                  Color(0xFF111C33),
                  Color(0xFF0A1120),
                ),
              )
            },
          )
          .padding(start = 10.dp, end = 4.dp, top = 0.dp, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(SignalCrimson))
          Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(SignalAmber))
          Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(NeonEmerald))
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = if (isVip) stringResource(R.string.vip_lighting_console) else "LIVE CONSOLE",
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 9.5.sp,
              fontWeight = if (isVip) FontWeight.ExtraBold else FontWeight.Medium,
            ),
            color = if (isVip) ImperialGoldBright else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = if (status == RunnerStatus.RUNNING) "ONLINE" else status.name,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
            color = if (status == RunnerStatus.RUNNING) NeonEmerald else if (isVip) RoyalGold else ElectricCyan,
          )
          if (showCopyLogBtn && lines.isNotEmpty()) {
            IconButton(
              onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val joined = lines.joinToString("\n") { it.rawText }
                cm?.setPrimaryClip(ClipData.newPlainText("Console Output", joined))
                copiedLogs = true
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("copy_console_button"),
            ) {
              Icon(
                imageVector = if (copiedLogs) Icons.Default.Check else AppIcons.ContentCopy,
                contentDescription = "Copy console output",
                tint = if (copiedLogs) NeonEmerald else ElectricCyan,
                modifier = Modifier.size(15.dp),
              )
            }
          }
          if (showDeleteAccountBtn) {
            IconButton(
              onClick = {
                if (confirmDeleteAccount) showDeleteConfirm = true else onDeleteAccounts()
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("delete_account_button"),
            ) {
              Icon(
                imageVector = AppIcons.PersonRemove,
                contentDescription = stringResource(R.string.cd_delete_account),
                tint = SignalCrimson,
                modifier = Modifier.size(16.dp),
              )
            }
          } else if (!showCopyLogBtn || lines.isEmpty()) {
            Spacer(modifier = Modifier.width(8.dp))
          }
        }
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(if (isVip) 1.6.dp else 1.dp)
          .background(neonBrush),
      )

      BoxWithConstraints(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                Color(0xFF060A13),
                Color(0xFF070C17),
                Color(0xFF050810),
              ),
            ),
          )
          .then(
            if (isVip && lightingMultiplier > 0f) {
              Modifier
                .background(
                  Brush.radialGradient(
                    colors = listOf(RoyalGold.copy(alpha = (0.08f * lightingMultiplier).coerceIn(0f, 0.22f)), Color.Transparent),
                    center = Offset(120f, 120f),
                    radius = 480f,
                  ),
                )
                .background(
                  Brush.radialGradient(
                    colors = listOf(ElectricCyan.copy(alpha = (0.07f * lightingMultiplier).coerceIn(0f, 0.2f)), Color.Transparent),
                    center = Offset(900f, 900f),
                    radius = 520f,
                  ),
                )
            } else {
              Modifier
            },
          ),
      ) {
        val viewportWidth = maxWidth - 20.dp
        val safeFontSp = terminalFontSizeSp.coerceIn(8, 16)
        val (spacingDp, lineHeightBoost) = when (terminalLineSpacing.uppercase()) {
          "COMPACT" -> 0.dp to 2
          "RELAXED" -> 4.dp to 7
          else -> 1.5.dp to 5
        }
        LazyColumn(
          state = listState,
          modifier = Modifier
            .fillMaxSize()
            .then(
              if (autoClearTopLogs && lines.size > 12) {
                Modifier
                  .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                  .drawWithContent {
                    drawContent()
                    drawRect(
                      brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.06f to Color.Black,
                        1.0f to Color.Black,
                      ),
                      blendMode = BlendMode.DstIn,
                    )
                  }
              } else {
                Modifier
              },
            )
            .then(if (terminalWordWrap) Modifier else Modifier.horizontalScroll(hScrollState))
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(spacingDp),
        ) {
          itemsIndexed(items = lines, key = { _, line -> line.id }) { index, line ->
            val cleanLine = remember(line.rawText) {
              line.rawText.replace(Regex("\u001B\\[[0-9;?]*[A-Za-z]"), "").trimStart()
            }
            val statusAccent = when {
              cleanLine.startsWith("[OK]") || cleanLine.startsWith("[✔]") || cleanLine.startsWith("[SUCCESS]") -> NeonEmerald
              cleanLine.startsWith("[!]") || cleanLine.startsWith("[ERROR]") || cleanLine.startsWith("[FAIL]") -> SignalCrimson
              cleanLine.startsWith("[*]") || cleanLine.startsWith("[↻]") || cleanLine.startsWith("[INFO]") -> ElectricCyan
              cleanLine.startsWith("$ ") || cleanLine.startsWith("› ") -> if (isVip) RoyalGold else ElectricCyan
              else -> null
            }
            Row(
              verticalAlignment = Alignment.Top,
              modifier = Modifier
                .then(
                  if (statusAccent != null) {
                    Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .background(statusAccent.copy(alpha = 0.055f))
                      .padding(horizontal = 4.dp, vertical = 1.dp)
                  } else {
                    Modifier.padding(horizontal = 4.dp)
                  },
                ),
            ) {
              if (statusAccent != null) {
                Box(
                  modifier = Modifier
                    .padding(top = 3.dp, end = 6.dp)
                    .width(2.2.dp)
                    .height((safeFontSp + lineHeightBoost - 4).dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(statusAccent.copy(alpha = 0.85f)),
                )
              }
              if (showLineNumbers) {
                Surface(
                  color = ElectricCyan.copy(alpha = 0.07f),
                  shape = RoundedCornerShape(4.dp),
                  modifier = Modifier.padding(end = 6.dp),
                ) {
                  Text(
                    text = "%03d".format(index + 1),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = (safeFontSp - 1).coerceAtLeast(7).sp,
                    lineHeight = (safeFontSp + lineHeightBoost).sp,
                    color = ElectricCyan.copy(alpha = 0.55f),
                    modifier = Modifier.padding(horizontal = 4.dp),
                  )
                }
              }
              Text(
                text = line.annotated,
                fontFamily = JetBrainsMonoFamily,
                fontSize = safeFontSp.sp,
                lineHeight = (safeFontSp + lineHeightBoost).sp,
                letterSpacing = 0.2.sp,
                softWrap = terminalWordWrap,
                color = Color(0xFFF1F5F9),
                modifier = if (terminalWordWrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = viewportWidth),
              )
            }
          }
        }

        if (!isAtBottom && lines.isNotEmpty()) {
          SmallFloatingActionButton(
            onClick = {
              coroutineScope.launch {
                listState.animateScrollToItem(lines.lastIndex)
              }
            },
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(end = if (allowFloatingWindow) 62.dp else 8.dp, bottom = 8.dp),
            containerColor = if (isVip) DeepGoldSurface else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (isVip) RoyalGold else ElectricCyan,
          ) {
            Icon(
              imageVector = AppIcons.ArrowDownward,
              contentDescription = stringResource(R.string.cd_scroll_bottom),
            )
          }
        }

        if (allowFloatingWindow) {
          FixedCornerFloatLauncher(
            isVip = isVip,
            isOverlayVisible = isOverlayVisible,
            hasOverlayPermission = hasOverlayPermission,
            rgbSweepBrush = rgbSweepBrush,
            rgbAngle = rgbAngle,
            onClick = onToggleFloating,
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(end = 8.dp, bottom = 8.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun CyberCommandDock(
  value: String,
  isRunningOrInstalling: Boolean,
  isVip: Boolean,
  isInputLocked: Boolean,
  neonBrush: Brush,
  onValueChange: (String) -> Unit,
  onSend: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }

  Surface(
    color = if (isVip) ObsidianGoldGlass else ObsidianFrost,
    shape = RoundedCornerShape(14.dp),
    shadowElevation = 8.dp,
    border = when {
      isInputLocked -> BorderStroke(1.1.dp, SignalAmber.copy(alpha = 0.65f))
      isFocused || isVip -> BorderStroke(1.7.dp, neonBrush)
      else -> BorderStroke(1.1.dp, MaterialTheme.colorScheme.outline)
    },
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            colors = if (isVip) {
              listOf(RoyalGold.copy(alpha = 0.09f), Color.Transparent)
            } else {
              listOf(GlassTopSpecular.copy(alpha = 0.06f), Color.Transparent)
            },
          ),
        )
        .padding(start = 11.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isInputLocked) {
        Icon(
          imageVector = Icons.Default.Lock,
          contentDescription = null,
          tint = SignalAmber,
          modifier = Modifier.size(14.dp),
        )
      } else {
        Text(
          text = if (isRunningOrInstalling) "›" else "$",
          fontFamily = JetBrainsMonoFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 15.sp,
          color = if (isVip) ChampagneGold else if (isRunningOrInstalling) ElectricCyan else NeonEmerald,
        )
      }
      Spacer(modifier = Modifier.width(7.dp))

      Box(
        modifier = Modifier.weight(1f),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (value.isEmpty() || isInputLocked) {
          Text(
            text = stringResource(if (isInputLocked) R.string.terminal_locked_hint else R.string.command_hint),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = if (isInputLocked) SignalAmber else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (!isInputLocked) {
          BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
              fontFamily = JetBrainsMonoFamily,
              fontSize = 12.5.sp,
              color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(if (isVip) RoyalGold else ElectricCyan),
            keyboardOptions = KeyboardOptions(
              keyboardType = KeyboardType.Ascii,
              imeAction = ImeAction.Send,
            ),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            modifier = Modifier
              .fillMaxWidth()
              .onFocusChanged { isFocused = it.isFocused }
              .testTag("command_input"),
          )
        }
      }

      Spacer(modifier = Modifier.width(4.dp))

      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .clickable(enabled = !isInputLocked, onClick = onSend)
          .testTag("send_button"),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(
              when {
                isInputLocked -> SolidColor(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                isVip -> Brush.linearGradient(listOf(ChampagneGold, RoyalGold, RoyalAmber))
                else -> Brush.linearGradient(listOf(ElectricCyan, NeonEmerald))
              },
              CircleShape,
            ),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = stringResource(R.string.cd_send),
            tint = when {
              isInputLocked -> MaterialTheme.colorScheme.onSurfaceVariant
              isVip -> OnRoyalGold
              else -> MaterialTheme.colorScheme.onPrimary
            },
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun PremiumUpdateDialog(
  updateUrl: String,
  customTitle: String = "",
  allowDismiss: Boolean = true,
  neonEdgeBrush: Brush,
  onOpenLink: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var copied by remember(updateUrl) { mutableStateOf(false) }

  Dialog(
    onDismissRequest = { if (allowDismiss) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.8.dp, neonEdgeBrush),
      tonalElevation = 12.dp,
      shadowElevation = 24.dp,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .widthIn(max = 420.dp)
        .testTag("premium_update_dialog"),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                ElectricCyan.copy(alpha = 0.14f),
                CyberViolet.copy(alpha = 0.08f),
                Color.Transparent,
              ),
            ),
          )
          .padding(horizontal = 20.dp, vertical = 22.dp),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(
            modifier = Modifier
              .size(64.dp)
              .clip(CircleShape)
              .background(
                Brush.linearGradient(
                  colors = listOf(
                    ElectricCyan.copy(alpha = 0.24f),
                    NeonEmerald.copy(alpha = 0.22f),
                  ),
                ),
              )
              .border(1.5.dp, neonEdgeBrush, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = AppIcons.RocketLaunch,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(30.dp),
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          Surface(
            color = SignalAmber.copy(alpha = 0.16f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.45f)),
          ) {
            Text(
              text = stringResource(R.string.update_badge),
              style = MaterialTheme.typography.labelSmall,
              color = SignalAmber,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Text(
            text = customTitle.ifBlank { stringResource(R.string.update_title) },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(8.dp))

          Text(
            text = stringResource(R.string.update_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(16.dp))

          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
            modifier = Modifier
              .fillMaxWidth()
              .clickable(onClick = onOpenLink),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = AppIcons.Link,
                  contentDescription = null,
                  tint = NeonEmerald,
                  modifier = Modifier.size(15.dp),
                )
                Text(
                  text = if (copied) {
                    stringResource(R.string.update_link_copied)
                  } else {
                    stringResource(R.string.update_link_label)
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = if (copied) NeonEmerald else ElectricCyan,
                )
              }

              Spacer(modifier = Modifier.height(4.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = updateUrl,
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 11.5.sp,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Update Link", updateUrl))
                    copied = true
                  },
                  modifier = Modifier.size(40.dp),
                ) {
                  Icon(
                    imageVector = if (copied) Icons.Default.Check else AppIcons.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_link),
                    tint = if (copied) NeonEmerald else ElectricCyan,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(18.dp))

          Button(
            onClick = onOpenLink,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = ElectricCyan,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("join_telegram_button"),
          ) {
            Icon(
              imageVector = AppIcons.OpenInNew,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.update_join_telegram),
              style = MaterialTheme.typography.labelLarge,
            )
          }

          if (allowDismiss) {
            Spacer(modifier = Modifier.height(6.dp))

            TextButton(
              onClick = onDismiss,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("dismiss_update_button"),
            ) {
              Text(
                text = stringResource(R.string.update_close),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

private fun formatDuration(totalSeconds: Long): String {
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0L) {
    "%02d:%02d:%02d".format(hours, minutes, seconds)
  } else {
    "%02d:%02d".format(minutes, seconds)
  }
}
