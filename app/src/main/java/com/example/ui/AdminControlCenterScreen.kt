package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.firebase.AdminLockoutRecord
import com.example.firebase.AdminVaultSecretsStatus
import com.example.firebase.AppUserRecord
import com.example.firebase.BlockedDeviceRecord
import com.example.firebase.GlobalAppConfigRecord
import com.example.firebase.TamperAlertRecord
import com.example.firebase.VercelAdminSecrets
import com.example.firebase.VipAccessState
import com.example.firebase.VipFreePostRecord
import com.example.firebase.VipKeyRecord
import com.example.ui.theme.CyberViolet
import com.example.ui.theme.DeepGoldSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ImperialGoldBright
import com.example.ui.theme.ImperialObsidian
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalCrimson

private data class AdminTabItem(
  val title: String,
  val icon: ImageVector,
)

@Composable
internal fun AdminControlCenterScreen(
  vipState: VipAccessState,
  adminUsers: List<AppUserRecord>,
  usersLastSyncedMs: Long,
  adminKeys: List<VipKeyRecord>,
  adminBlockedDevices: List<BlockedDeviceRecord>,
  adminLockouts: List<AdminLockoutRecord>,
  adminTamperAlerts: List<TamperAlertRecord>,
  globalConfig: GlobalAppConfigRecord,
  vipFreePost: VipFreePostRecord,
  isAdminSyncing: Boolean,
  adminNotice: String?,
  isPasswordChanging: Boolean,
  passwordChangeError: String?,
  passwordChangeSuccess: String?,
  vaultSecretsStatus: AdminVaultSecretsStatus,
  isVaultSecretsSaving: Boolean,
  vaultSecretsError: String?,
  vaultSecretsSuccess: String?,
  vercelAdminSecrets: VercelAdminSecrets,
  vercelVerifyInProgress: Boolean,
  vercelVerifyMessage: String?,
  vercelVerifyOk: Boolean?,
  currentSigningCertSha256: String,
  pyLockState: PyLockToolState,
  rgbSweepBrush: Brush,
  onClearNotice: () -> Unit,
  onClearPasswordMessages: () -> Unit,
  onChangeOnlinePassword: (currentPassword: String, newPassword: String, confirmPassword: String) -> Unit,
  onSaveVaultPasswords: (freePassword: String, vipPassword: String, vercelAdminSecret: String) -> Unit,
  onVerifyVercelEndpoint: (rawUrl: String, hmacSecret: String, requestPass: String, adminSecret: String, masterKey: String) -> Unit,
  onSaveVercelDraft: (rawUrl: String, hmacSecret: String, requestPass: String, adminSecret: String, masterKey: String, usingBuiltinPassport: Boolean) -> Unit,
  onResetVercelToBuiltinPassport: (currentUrl: String) -> Unit,
  onClearVercelVerifyMessages: () -> Unit,
  onPinCurrentApkSignature: () -> Unit,
  onClearPinnedSignatures: () -> Unit,
  onClearVaultSecretMessages: () -> Unit,
  onPickPyLockUri: (android.net.Uri) -> Unit,
  onEncryptPyLockScript: (mode: PyLockPasswordMode, customPassword: String, keepExactName: Boolean) -> Unit,
  onUnlockLockedFile: (mode: PyLockPasswordMode, customPassword: String) -> Unit,
  onDirectDownloadPyLock: ((String, String) -> Unit) -> Unit,
  onClearPyLockTool: () -> Unit,
  onClearPyLockMessages: () -> Unit,
  onSignOutAdmin: () -> Unit,
  onRefreshKeys: () -> Unit,
  onForceSyncUsers: () -> Unit,
  onCreateKey: (customKey: String, keyPrefix: String, totalHours: Int, maxUsers: Int, note: String) -> Unit,
  onBulkCreateKeys: (count: Int, keyPrefix: String, totalHours: Int, maxUsers: Int, note: String) -> Unit,
  onToggleKey: (keyId: String, active: Boolean) -> Unit,
  onExtendKeyHours: (keyId: String, extraHours: Int) -> Unit,
  onIncreaseKeySlots: (keyId: String, extraSlots: Int) -> Unit,
  onDeleteKey: (keyId: String) -> Unit,
  onRevokeVipKey: (keyId: String) -> Unit,
  onShowNotice: (String) -> Unit,
  onPublishVipFreePost: (enabled: Boolean, title: String, content: String, linkUrl: String) -> Unit,
  onBlockDevice: (deviceId: String, deviceName: String, reason: String) -> Unit,
  onUnblockDevice: (deviceId: String, deviceName: String) -> Unit,
  onUnlockAdminLockout: (deviceId: String, deviceName: String) -> Unit,
  onMarkTamperAlertRead: (String) -> Unit,
  onDeleteTamperAlert: (String) -> Unit,
  onUpdateGlobalConfig: (GlobalAppConfigRecord) -> Unit,
  onResetGlobalConfig: () -> Unit,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)

  var selectedTab by remember { mutableIntStateOf(0) }
  val lockedCount = adminLockouts.count { it.locked }
  val unreadAlertsCount = adminTamperAlerts.count { !it.read }
  val totalAlertBadge = lockedCount + unreadAlertsCount
  val openKeysCount = adminKeys.count { it.active && !it.isSlotsExhausted }
  val tabs = remember(adminUsers.size, adminKeys.size, totalAlertBadge) {
    listOf(
      AdminTabItem("Command Deck", AppIcons.Dashboard),
      AdminTabItem("App Studio", AppIcons.Palette),
      AdminTabItem("VIP Keys (${adminKeys.size})", AppIcons.Key),
      AdminTabItem("Free Post", AppIcons.Campaign),
      AdminTabItem(
        if (totalAlertBadge > 0) "Users (${adminUsers.size} · $totalAlertBadge!)" else "Users (${adminUsers.size})",
        AppIcons.People,
      ),
      AdminTabItem("File Lock", Icons.Default.Lock),
      AdminTabItem("Security", AppIcons.Shield),
    )
  }

  val backdropTransition = rememberInfiniteTransition(label = "adminCyberBackdrop")
  val auraPulse by backdropTransition.animateFloat(
    initialValue = 0.09f,
    targetValue = 0.19f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 3600, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "adminAuraPulse",
  )

  Scaffold(
    modifier = Modifier
      .fillMaxSize()
      .testTag("admin_control_screen"),
    containerColor = ImperialObsidian,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize()) {
      Image(
        painter = painterResource(R.drawable.img_admin_panel_bg_1796443882684),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxSize()
          .alpha(0.38f),
      )

      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                Color(0xC8040712),
                Color(0x98090F20),
                Color(0xD8040610),
              ),
            ),
          )
          .background(
            Brush.radialGradient(
              colors = listOf(
                RoyalGold.copy(alpha = auraPulse),
                CyberViolet.copy(alpha = auraPulse * 0.72f),
                Color.Transparent,
              ),
              center = Offset(180f, 140f),
              radius = 960f,
            ),
          )
          .background(
            Brush.radialGradient(
              colors = listOf(
                ElectricCyan.copy(alpha = auraPulse * 0.85f),
                NeonMagenta.copy(alpha = auraPulse * 0.45f),
                NeonEmerald.copy(alpha = auraPulse * 0.35f),
                Color.Transparent,
              ),
              center = Offset(920f, 1680f),
              radius = 1080f,
            ),
          ),
      )

      Canvas(modifier = Modifier.fillMaxSize()) {
        val step = 52.dp.toPx()
        var x = step * 0.5f
        while (x < size.width) {
          drawLine(
            color = ElectricCyan.copy(alpha = 0.045f),
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = 1f,
          )
          x += step
        }
        var y = step * 0.5f
        while (y < size.height) {
          drawLine(
            color = RoyalGold.copy(alpha = 0.04f),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f,
          )
          y += step
        }
        drawCircle(
          color = RoyalGold.copy(alpha = 0.08f),
          radius = size.minDimension * 0.42f,
          center = Offset(size.width * 0.5f, size.height * 0.24f),
          style = Stroke(width = 1.2.dp.toPx()),
        )
        drawCircle(
          color = ElectricCyan.copy(alpha = 0.06f),
          radius = size.minDimension * 0.56f,
          center = Offset(size.width * 0.5f, size.height * 0.24f),
          style = Stroke(width = 1.dp.toPx()),
        )
      }

      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 820.dp)
          .align(Alignment.TopCenter)
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          color = DeepGoldSurface.copy(alpha = 0.85f),
          shape = RoundedCornerShape(18.dp),
          border = BorderStroke(1.5.dp, rgbSweepBrush),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.weight(1f),
            ) {
              IconButton(
                onClick = onBack,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("admin_back_button"),
              ) {
                Icon(
                  imageVector = AppIcons.ArrowBack,
                  contentDescription = "Back to terminal",
                  tint = ImperialGoldBright,
                  modifier = Modifier.size(22.dp),
                )
              }

              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = "ADMIN CONTROL CENTER",
                    style = MaterialTheme.typography.titleSmall.copy(
                      fontWeight = FontWeight.ExtraBold,
                      letterSpacing = 0.9.sp,
                    ),
                    color = ImperialGoldBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Surface(
                    color = NeonEmerald.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(0.8.dp, NeonEmerald.copy(alpha = 0.6f)),
                  ) {
                    Text(
                      text = "V5 VAULT",
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                      ),
                      color = NeonEmerald,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                  }
                }
                Text(
                  text = "${vipState.adminEmail.ifBlank { "Administrator" }} · ID ${vipState.deviceShieldId.take(8).uppercase()}",
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 10.sp,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              if (totalAlertBadge > 0) {
                Surface(
                  onClick = { selectedTab = 4 },
                  color = SignalCrimson.copy(alpha = 0.2f),
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.7f)),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(
                      imageVector = AppIcons.GppBad,
                      contentDescription = "Locked or tamper intruder alert",
                      tint = SignalCrimson,
                      modifier = Modifier.size(13.dp),
                    )
                    Text(
                      text = "$totalAlertBadge",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                      color = SignalCrimson,
                    )
                  }
                }
              }

              IconButton(
                onClick = onRefreshKeys,
                enabled = !isAdminSyncing,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("admin_refresh_button"),
              ) {
                if (isAdminSyncing) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = ElectricCyan,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Sync from Firebase",
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }

              IconButton(
                onClick = onSignOutAdmin,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("admin_top_signout_button"),
              ) {
                Icon(
                  imageVector = AppIcons.Logout,
                  contentDescription = "Sign Out Admin",
                  tint = SignalCrimson,
                  modifier = Modifier.size(19.dp),
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.2.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          tabs.forEachIndexed { idx, tab ->
            val selected = idx == selectedTab
            Surface(
              onClick = { selectedTab = idx },
              shape = RoundedCornerShape(999.dp),
              color = if (selected) RoyalGold else Color.Transparent,
              border = if (selected) BorderStroke(1.dp, ImperialGoldBright) else null,
              modifier = Modifier
                .height(38.dp)
                .testTag("admin_tab_$idx"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 13.dp),
              ) {
                Icon(
                  imageVector = tab.icon,
                  contentDescription = null,
                  tint = if (selected) OnRoyalGold else RoyalGold.copy(alpha = 0.85f),
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = tab.title,
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                  ),
                  color = if (selected) OnRoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
            }
          }
        }

        AnimatedVisibility(visible = !adminNotice.isNullOrBlank()) {
          Surface(
            onClick = onClearNotice,
            color = NeonEmerald.copy(alpha = 0.14f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = adminNotice.orEmpty(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = NeonEmerald,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = "Dismiss",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                ),
                color = ElectricCyan,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }

        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        ) {
          when (selectedTab) {
            0 -> AdminOverviewTab(
              adminKeys = adminKeys,
              usersCount = adminUsers.size,
              blockedCount = adminBlockedDevices.size,
              lockedCount = lockedCount,
              globalConfig = globalConfig,
              onUpdateGlobalConfig = onUpdateGlobalConfig,
            )
            1 -> AdminCustomizationTab(
              globalConfig = globalConfig,
              onSaveConfig = onUpdateGlobalConfig,
              onResetDefaults = onResetGlobalConfig,
            )
            2 -> AdminKeysTab(
              adminKeys = adminKeys,
              onCreateKey = onCreateKey,
              onBulkCreateKeys = onBulkCreateKeys,
              onToggleKey = onToggleKey,
              onExtendKeyHours = onExtendKeyHours,
              onIncreaseKeySlots = onIncreaseKeySlots,
              onDeleteKey = onDeleteKey,
              onShowNotice = onShowNotice,
            )
            3 -> AdminFreePostTab(
              currentPost = vipFreePost,
              onPublishPost = onPublishVipFreePost,
            )
            4 -> AdminLiveDevicesTab(
              myDeviceId = vipState.deviceShieldId,
              adminUsers = adminUsers,
              usersLastSyncedMs = usersLastSyncedMs,
              adminKeys = adminKeys,
              blockedDevices = adminBlockedDevices,
              adminLockouts = adminLockouts,
              tamperAlerts = adminTamperAlerts,
              isSyncing = isAdminSyncing,
              onSyncAll = onRefreshKeys,
              onForceSyncUsers = onForceSyncUsers,
              onRevokeVipKey = onRevokeVipKey,
              onBlockDevice = onBlockDevice,
              onUnblockDevice = onUnblockDevice,
              onUnlockAdminLockout = onUnlockAdminLockout,
              onMarkTamperAlertRead = onMarkTamperAlertRead,
              onDeleteTamperAlert = onDeleteTamperAlert,
              onShowNotice = onShowNotice,
            )
            5 -> AdminFileLockTab(
              vaultSecretsStatus = vaultSecretsStatus,
              pyLockState = pyLockState,
              onPickFileUri = onPickPyLockUri,
              onLockSelectedFile = onEncryptPyLockScript,
              onUnlockSelectedFile = onUnlockLockedFile,
              onDirectDownload = onDirectDownloadPyLock,
              onClearTool = onClearPyLockTool,
              onClearMessages = onClearPyLockMessages,
              onOpenSecurityTab = { selectedTab = 6 },
              onShowNotice = onShowNotice,
            )
            6 -> AdminSecurityTab(
              vipState = vipState,
              globalConfig = globalConfig,
              totalKeysCount = adminKeys.size,
              openKeysCount = openKeysCount,
              blockedDevicesCount = adminBlockedDevices.size,
              lockedDevicesCount = lockedCount,
              isPasswordChanging = isPasswordChanging,
              passwordChangeError = passwordChangeError,
              passwordChangeSuccess = passwordChangeSuccess,
              vaultSecretsStatus = vaultSecretsStatus,
              isVaultSecretsSaving = isVaultSecretsSaving,
              vaultSecretsError = vaultSecretsError,
              vaultSecretsSuccess = vaultSecretsSuccess,
              vercelAdminSecrets = vercelAdminSecrets,
              vercelVerifyInProgress = vercelVerifyInProgress,
              vercelVerifyMessage = vercelVerifyMessage,
              vercelVerifyOk = vercelVerifyOk,
              currentSigningCertSha256 = currentSigningCertSha256,
              onClearPasswordMessages = onClearPasswordMessages,
              onChangeOnlinePassword = onChangeOnlinePassword,
              onSaveVaultPasswords = onSaveVaultPasswords,
              onVerifyVercelEndpoint = onVerifyVercelEndpoint,
              onSaveVercelDraft = onSaveVercelDraft,
              onResetVercelToBuiltinPassport = onResetVercelToBuiltinPassport,
              onClearVercelVerifyMessages = onClearVercelVerifyMessages,
              onPinCurrentApkSignature = onPinCurrentApkSignature,
              onClearPinnedSignatures = onClearPinnedSignatures,
              onClearVaultSecretMessages = onClearVaultSecretMessages,
              onOpenFileLockTab = { selectedTab = 5 },
              onShowNotice = onShowNotice,
              onSignOutAdmin = onSignOutAdmin,
            )
          }
        }

        Spacer(modifier = Modifier.height(2.dp))
      }
      }
    }
  }
}
