package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.firebase.AdminLockoutRecord
import com.example.firebase.AppUserRecord
import com.example.firebase.BlockedDeviceRecord
import com.example.firebase.LocalVipVaultStore
import com.example.firebase.TamperAlertRecord
import com.example.firebase.VipKeyRecord
import com.example.ui.theme.DeepGoldSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCrimson
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun AdminLiveDevicesTab(
  myDeviceId: String,
  adminUsers: List<AppUserRecord>,
  usersLastSyncedMs: Long,
  adminKeys: List<VipKeyRecord>,
  blockedDevices: List<BlockedDeviceRecord>,
  adminLockouts: List<AdminLockoutRecord>,
  tamperAlerts: List<TamperAlertRecord>,
  isSyncing: Boolean,
  onSyncAll: () -> Unit,
  onForceSyncUsers: () -> Unit,
  onRevokeVipKey: (String) -> Unit,
  onBlockDevice: (String, String, String) -> Unit,
  onUnblockDevice: (String, String) -> Unit,
  onUnlockAdminLockout: (String, String) -> Unit,
  onMarkTamperAlertRead: (String) -> Unit,
  onDeleteTamperAlert: (String) -> Unit,
  onShowNotice: (String) -> Unit,
) {
  val context = LocalContext.current
  var subTab by remember { mutableIntStateOf(0) }
  var deviceSearch by remember { mutableStateOf("") }
  var userFilter by remember { mutableIntStateOf(0) }
  var deviceFilter by remember { mutableIntStateOf(0) }
  var pendingBlockTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
  var blockReasonInput by remember { mutableStateOf("Blocked by Admin") }
  val blockedIds = remember(blockedDevices) { blockedDevices.map { it.deviceId }.toSet() }
  val lockedCount = remember(adminLockouts) { adminLockouts.count { it.locked } }
  val unreadTamperCount = remember(tamperAlerts) { tamperAlerts.count { !it.read } }

  val filteredUsers = remember(adminUsers, deviceSearch, userFilter) {
    val q = deviceSearch.trim()
    adminUsers.filter { user ->
      val passesFilter = when (userFilter) {
        1 -> user.vipActive
        2 -> !user.vipActive
        else -> true
      }
      val passesSearch = q.isEmpty() ||
        user.deviceName.contains(q, ignoreCase = true) ||
        user.deviceId.contains(q, ignoreCase = true) ||
        user.appVersion.contains(q, ignoreCase = true)
      passesFilter && passesSearch
    }
  }

  val activatedKeys = remember(adminKeys) {
    adminKeys.filter { it.effectiveUsedCount > 0 || it.usedByDeviceId.isNotBlank() }
  }

  val filteredActivated = remember(activatedKeys, deviceSearch, deviceFilter) {
    val q = deviceSearch.trim()
    activatedKeys.filter { key ->
      val passesFilter = when (deviceFilter) {
        1 -> key.active
        2 -> !key.active || key.isSlotsExhausted
        else -> true
      }
      val passesSearch = q.isEmpty() ||
        key.id.contains(q, ignoreCase = true) ||
        key.usedByDeviceName.contains(q, ignoreCase = true) ||
        key.usedByDeviceId.contains(q, ignoreCase = true) ||
        key.note.contains(q, ignoreCase = true)
      passesFilter && passesSearch
    }
  }

  pendingBlockTarget?.let { (targetId, targetName) ->
    AlertDialog(
      onDismissRequest = { pendingBlockTarget = null },
      containerColor = MaterialTheme.colorScheme.surface,
      title = { Text("Block Device Access", color = SignalCrimson) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(targetName, style = MaterialTheme.typography.labelMedium, color = RoyalGold)
          OutlinedTextField(
            value = blockReasonInput,
            onValueChange = { blockReasonInput = it.take(200) },
            singleLine = true,
            placeholder = { Text("Reason (e.g. Spam or Policy Violation)", fontSize = 11.5.sp) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = { onBlockDevice(targetId, targetName, blockReasonInput); pendingBlockTarget = null },
          colors = ButtonDefaults.buttonColors(containerColor = SignalCrimson, contentColor = Color.White),
        ) { Text("Confirm Block") }
      },
      dismissButton = { TextButton(onClick = { pendingBlockTarget = null }) { Text("Cancel") } },
    )
  }

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DeviceSubTabChip("Users (${adminUsers.size})", subTab == 0, ElectricCyan, Modifier.testTag("admin_users_subtab")) { subTab = 0 }
        DeviceSubTabChip("Activated Keys (${activatedKeys.size})", subTab == 1, NeonEmerald) { subTab = 1 }
        DeviceSubTabChip("Blocked (${blockedDevices.size})", subTab == 2, SignalCrimson) { subTab = 2 }
        DeviceSubTabChip("Lockouts ($lockedCount)", subTab == 3, SignalAmber, Modifier.testTag("admin_lockouts_subtab")) { subTab = 3 }
        DeviceSubTabChip(
          if (unreadTamperCount > 0) "Tamper (${tamperAlerts.size} · $unreadTamperCount!)" else "Tamper (${tamperAlerts.size})",
          subTab == 4,
          SignalCrimson,
          Modifier.testTag("admin_tamper_alerts_subtab"),
        ) { subTab = 4 }
      }
      Spacer(modifier = Modifier.width(6.dp))
      OutlinedButton(
        onClick = onSyncAll,
        enabled = !isSyncing,
        shape = RoundedCornerShape(999.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.5f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
      ) {
        if (isSyncing) {
          CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = NeonEmerald)
        } else {
          Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text("Sync", style = MaterialTheme.typography.labelSmall)
      }
    }

    when (subTab) {
      0 -> {
        Surface(
          color = ElectricCyan.copy(alpha = 0.08f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = "1-Request Cache (2.5h)",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = ElectricCyan,
              )
              Text(
                text = formatUsersCacheStatus(usersLastSyncedMs),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            OutlinedButton(
              onClick = onForceSyncUsers,
              enabled = !isSyncing,
              shape = RoundedCornerShape(999.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.65f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalGold),
              modifier = Modifier.testTag("admin_force_sync_users_button"),
            ) {
              Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Force Sync", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
          }
        }

        OutlinedTextField(
          value = deviceSearch,
          onValueChange = { deviceSearch = it },
          singleLine = true,
          placeholder = { Text("Search phone name, Shield ID, or version…", fontSize = 11.sp) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = ElectricCyan) },
          textStyle = TextStyle(fontSize = 11.5.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("All", "VIP", "Free").forEachIndexed { idx, label ->
            val sel = userFilter == idx
            val chipColor = when (idx) {
              1 -> RoyalGold
              2 -> ElectricCyan
              else -> NeonEmerald
            }
            Surface(
              onClick = { userFilter = idx },
              shape = RoundedCornerShape(999.dp),
              color = if (sel) chipColor.copy(alpha = 0.18f) else Color.Transparent,
              border = BorderStroke(1.dp, if (sel) chipColor else MaterialTheme.colorScheme.outline),
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (sel) chipColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
        }

        if (filteredUsers.isEmpty()) {
          Text(
            text = if (usersLastSyncedMs == 0L) "Tap Force Sync to fetch up to 150 active V5 users in 1 query." else "No V5 users match your filter.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
          )
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items = filteredUsers, key = { it.deviceId }) { user ->
              val isThisAdminDevice = user.deviceId.isNotBlank() && user.deviceId == myDeviceId
              val isAlreadyBlocked = user.deviceId.isNotBlank() && blockedIds.contains(user.deviceId)
              val labelName = user.deviceName.ifBlank { "Android Device" }
              val borderTint = when {
                isAlreadyBlocked -> SignalCrimson.copy(alpha = 0.6f)
                user.vipActive -> RoyalGold.copy(alpha = 0.5f)
                else -> ElectricCyan.copy(alpha = 0.34f)
              }

              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, borderTint),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Icon(
                      imageVector = AppIcons.PhoneAndroid,
                      contentDescription = null,
                      tint = when {
                        isAlreadyBlocked -> SignalCrimson
                        user.vipActive -> RoyalGold
                        else -> ElectricCyan
                      },
                      modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                          text = labelName,
                          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                          color = MaterialTheme.colorScheme.onSurface,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isThisAdminDevice) {
                          Text("(You)", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = NeonEmerald)
                        }
                      }
                      Text(
                        text = "v${user.appVersion} · ${formatShortTimestamp(user.lastSeenAt?.toDate()?.time ?: 0L)} · ${user.deviceId.take(10).uppercase()}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable {
                          copyAdminText(context, "Device Shield ID", user.deviceId)
                          onShowNotice("Copied ID for $labelName")
                        },
                      )
                    }
                  }

                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                      color = if (user.vipActive) DeepGoldSurface else ElectricCyan.copy(alpha = 0.12f),
                      shape = RoundedCornerShape(999.dp),
                      border = BorderStroke(
                        1.dp,
                        if (user.vipActive) RoyalGold.copy(alpha = 0.65f) else ElectricCyan.copy(alpha = 0.45f),
                      ),
                    ) {
                      Text(
                        text = if (user.vipActive) "VIP" else "FREE",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 9.sp),
                        color = if (user.vipActive) RoyalGold else ElectricCyan,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                      )
                    }

                    if (user.deviceId.isNotBlank() && !isThisAdminDevice) {
                      IconButton(
                        onClick = {
                          if (isAlreadyBlocked) onUnblockDevice(user.deviceId, labelName)
                          else {
                            blockReasonInput = "Blocked by Admin"
                            pendingBlockTarget = user.deviceId to labelName
                          }
                        },
                        modifier = Modifier.size(36.dp),
                      ) {
                        Icon(
                          imageVector = if (isAlreadyBlocked) Icons.Default.CheckCircle else AppIcons.Block,
                          contentDescription = if (isAlreadyBlocked) "Unblock device" else "Block device",
                          tint = if (isAlreadyBlocked) NeonEmerald else SignalCrimson,
                          modifier = Modifier.size(17.dp),
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      1 -> {
        OutlinedTextField(
          value = deviceSearch,
          onValueChange = { deviceSearch = it },
          singleLine = true,
          placeholder = { Text("Search key ID, device name, or Shield ID…", fontSize = 11.sp) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = ElectricCyan) },
          textStyle = TextStyle(fontSize = 11.5.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("All", "Active", "Off / Full").forEachIndexed { idx, label ->
            val sel = deviceFilter == idx
            Surface(
              onClick = { deviceFilter = idx },
              shape = RoundedCornerShape(999.dp),
              color = if (sel) RoyalGold.copy(alpha = 0.18f) else Color.Transparent,
              border = BorderStroke(1.dp, if (sel) RoyalGold else MaterialTheme.colorScheme.outline),
            ) {
              Text(label, style = MaterialTheme.typography.labelSmall, color = if (sel) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
            }
          }
        }
        if (filteredActivated.isEmpty()) {
          Text("No activated keys or bound devices found.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items = filteredActivated, key = { it.id }) { keyDoc ->
              val devId = keyDoc.usedByDeviceId
              val isThisAdminDevice = devId.isNotBlank() && devId == myDeviceId
              val isAlreadyBlocked = devId.isNotBlank() && blockedIds.contains(devId)
              val labelName = keyDoc.usedByDeviceName.ifBlank { "Bound Device" }

              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                  1.dp,
                  when {
                    isAlreadyBlocked -> SignalCrimson.copy(alpha = 0.55f)
                    keyDoc.active -> RoyalGold.copy(alpha = 0.45f)
                    else -> ElectricCyan.copy(alpha = 0.3f)
                  },
                ),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    Icon(AppIcons.PhoneAndroid, contentDescription = null, tint = if (keyDoc.active) RoyalGold else ElectricCyan, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(labelName, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (isThisAdminDevice) Text("(You)", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = NeonEmerald)
                      }
                      Text(
                        text = "${keyDoc.id} · ${keyDoc.effectiveUsedCount}/${keyDoc.effectiveMaxUsers} · ${keyDoc.formattedDuration}" +
                          if (devId.isNotBlank()) " · ${devId.take(10).uppercase()}" else "",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable {
                          val clipText = devId.ifBlank { keyDoc.id }
                          copyAdminText(context, "Device / Key ID", clipText)
                          onShowNotice("Copied ID for $labelName")
                        },
                      )
                    }
                  }
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                      color = if (keyDoc.active) DeepGoldSurface else SignalCrimson.copy(alpha = 0.14f),
                      shape = RoundedCornerShape(999.dp),
                      border = BorderStroke(1.dp, if (keyDoc.active) RoyalGold.copy(alpha = 0.6f) else SignalCrimson.copy(alpha = 0.5f)),
                    ) {
                      Text(
                        text = if (keyDoc.active) "VIP" else "OFF",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                        color = if (keyDoc.active) RoyalGold else SignalCrimson,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                      )
                    }
                    if (keyDoc.active) {
                      IconButton(onClick = { onRevokeVipKey(keyDoc.id) }, modifier = Modifier.size(36.dp)) {
                        Icon(AppIcons.VerifiedUser, contentDescription = "Disable VIP key", tint = SignalAmber, modifier = Modifier.size(16.dp))
                      }
                    }
                    if (devId.isNotBlank() && !isThisAdminDevice) {
                      IconButton(
                        onClick = {
                          if (isAlreadyBlocked) onUnblockDevice(devId, labelName)
                          else { blockReasonInput = "Blocked by Admin"; pendingBlockTarget = devId to labelName }
                        },
                        modifier = Modifier.size(36.dp),
                      ) {
                        Icon(if (isAlreadyBlocked) Icons.Default.CheckCircle else AppIcons.Block, contentDescription = if (isAlreadyBlocked) "Unblock device" else "Block device", tint = if (isAlreadyBlocked) NeonEmerald else SignalCrimson, modifier = Modifier.size(17.dp))
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      2 -> {
        if (blockedDevices.isEmpty()) {
          Text("No blocked devices right now.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items = blockedDevices, key = { it.id }) { blocked ->
              Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.45f)), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(blocked.deviceName.ifBlank { "Blocked Device" }, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${blocked.reason.ifBlank { "Blocked" }} · ${blocked.deviceId.take(10).uppercase()}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = SignalCrimson, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                  OutlinedButton(onClick = { onUnblockDevice(blocked.deviceId, blocked.deviceName) }, shape = RoundedCornerShape(999.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), border = BorderStroke(1.dp, NeonEmerald), colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald)) {
                    Text("Unblock", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }
        }
      }

      3 -> {
        val visibleLockouts = remember(adminLockouts) { adminLockouts.filter { it.locked || it.failedAttempts > 0 } }
        if (visibleLockouts.isEmpty()) {
          Text("No brute-force Admin login lockouts recorded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items = visibleLockouts, key = { it.id }) { lockout ->
              val accent = if (lockout.locked) SignalCrimson else SignalAmber
              Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Icon(AppIcons.GppBad, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                      Text(lockout.deviceName.ifBlank { "Unknown Device" }, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                      text = if (lockout.locked) "LOCKED (${lockout.failedAttempts}/5 attempts) · ID ${lockout.deviceId.take(10).uppercase()}" else "Warning (${lockout.failedAttempts}/5 attempts) · ID ${lockout.deviceId.take(10).uppercase()}",
                      fontFamily = JetBrainsMonoFamily,
                      fontSize = 9.5.sp,
                      color = accent,
                    )
                    if (lockout.reason.isNotBlank()) {
                      Text(lockout.reason, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                  OutlinedButton(
                    onClick = { onUnlockAdminLockout(lockout.deviceId, lockout.deviceName) },
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    border = BorderStroke(1.dp, NeonEmerald),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
                    modifier = Modifier.testTag("admin_unlock_lockout_button"),
                  ) {
                    Icon(AppIcons.LockOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Unlock Device", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                  }
                }
              }
            }
          }
        }
      }

      else -> {
        if (tamperAlerts.isEmpty()) {
          Text("No tamper or crack attempts reported.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items = tamperAlerts, key = { it.id }) { alert ->
              val isBlocked = alert.deviceId.isNotBlank() && blockedIds.contains(alert.deviceId)
              val accent = if (!alert.read) SignalCrimson else SignalAmber
              val labelName = alert.deviceName.ifBlank { "Unknown Device" }
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                      Icon(AppIcons.GppBad, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                      Text(
                        text = labelName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                      )
                      if (!alert.read) {
                        Surface(
                          color = SignalCrimson.copy(alpha = 0.2f),
                          shape = RoundedCornerShape(999.dp),
                          border = BorderStroke(0.8.dp, SignalCrimson.copy(alpha = 0.7f)),
                        ) {
                          Text(
                            text = "NEW",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.ExtraBold),
                            color = SignalCrimson,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                          )
                        }
                      }
                    }
                    IconButton(
                      onClick = { onDeleteTamperAlert(alert.id) },
                      modifier = Modifier.size(36.dp),
                    ) {
                      Icon(
                        imageVector = AppIcons.DeleteOutline,
                        contentDescription = "Dismiss tamper alert",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                  Text(
                    text = alert.reason.ifBlank { "TAMPER_SHIELD" },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                  )
                  Text(
                    text = "v${alert.appVersion} · ${formatShortTimestamp(alert.createdAt?.toDate()?.time ?: 0L)} · ${alert.deviceId.take(12).uppercase()}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable {
                      copyAdminText(context, "Tamper Device ID", alert.deviceId)
                      onShowNotice("Copied ID for $labelName")
                    },
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!alert.read) {
                      OutlinedButton(
                        onClick = { onMarkTamperAlertRead(alert.id) },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, ElectricCyan),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                      ) {
                        Text("Mark Read", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                      }
                    }
                    if (isBlocked && alert.deviceId.isNotBlank()) {
                      OutlinedButton(
                        onClick = { onUnblockDevice(alert.deviceId, labelName) },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, NeonEmerald),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
                      ) {
                        Text("Unblock", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DeviceSubTabChip(label: String, selected: Boolean, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(999.dp),
    color = if (selected) accent.copy(alpha = 0.2f) else Color.Transparent,
    border = BorderStroke(1.dp, if (selected) accent else MaterialTheme.colorScheme.outline),
    modifier = modifier,
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
  }
}

private fun formatUsersCacheStatus(lastSyncedMs: Long): String {
  if (lastSyncedMs <= 0L) return "Tap Force Sync to load users"
  val elapsed = (System.currentTimeMillis() - lastSyncedMs).coerceAtLeast(0L)
  val remaining = (LocalVipVaultStore.USER_DIRECTORY_TTL_MS - elapsed).coerceAtLeast(0L)
  if (remaining == 0L) return "Cache expired · ready to refresh"
  val mins = (remaining / 60_000L).toInt()
  val hrs = mins / 60
  val remMins = mins % 60
  return if (hrs > 0) "Next auto-sync in ${hrs}h ${remMins}m" else "Next auto-sync in ${remMins}m"
}

private fun formatShortTimestamp(epochMs: Long): String {
  if (epochMs <= 0L) return "Unknown"
  val diff = (System.currentTimeMillis() - epochMs).coerceAtLeast(0L)
  val mins = diff / 60_000L
  return when {
    mins < 2 -> "Just now"
    mins < 60 -> "${mins}m ago"
    mins < 24 * 60 -> "${mins / 60}h ago"
    else -> SimpleDateFormat("MMM d", Locale.US).format(Date(epochMs))
  }
}
