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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.firebase.VipKeyRecord
import com.example.firebase.formatKeyDurationHours
import com.example.ui.theme.CyberViolet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ImperialGoldBright
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCrimson

@Composable
internal fun AdminKeysTab(
  adminKeys: List<VipKeyRecord>,
  onCreateKey: (customKey: String, keyPrefix: String, totalHours: Int, maxUsers: Int, note: String) -> Unit,
  onBulkCreateKeys: (count: Int, keyPrefix: String, totalHours: Int, maxUsers: Int, note: String) -> Unit,
  onToggleKey: (keyId: String, active: Boolean) -> Unit,
  onExtendKeyHours: (keyId: String, extraHours: Int) -> Unit,
  onIncreaseKeySlots: (keyId: String, extraSlots: Int) -> Unit,
  onDeleteKey: (keyId: String) -> Unit,
  onShowNotice: (String) -> Unit,
) {
  val context = LocalContext.current
  var customKey by remember { mutableStateOf("") }
  var keyPrefix by remember { mutableStateOf("ARIYAN") }
  var note by remember { mutableStateOf("") }
  var daysText by remember { mutableStateOf("1") }
  var hoursText by remember { mutableStateOf("0") }
  var maxUsersText by remember { mutableStateOf("1") }
  var filterMode by remember { mutableIntStateOf(0) }
  var searchQuery by remember { mutableStateOf("") }
  var lastCopiedId by remember { mutableStateOf<String?>(null) }

  val parsedDays = (daysText.toIntOrNull() ?: 0).coerceIn(0, 30)
  val parsedHours = (hoursText.toIntOrNull() ?: 0).coerceIn(0, 720)
  val totalValidityHours = (parsedDays * 24 + parsedHours).coerceIn(1, 720)
  val formattedTargetDuration = formatKeyDurationHours(totalValidityHours.toLong())
  val parsedMaxUsers = (maxUsersText.toIntOrNull() ?: 1).coerceIn(1, 10000)

  val openKeys = remember(adminKeys) { adminKeys.filter { it.active && !it.isSlotsExhausted } }
  val filteredKeys = remember(adminKeys, filterMode, searchQuery) {
    val q = searchQuery.trim()
    adminKeys.filter { key ->
      val passesFilter = when (filterMode) {
        1 -> key.active && !key.isSlotsExhausted
        2 -> key.active && key.isSlotsExhausted
        3 -> !key.active
        else -> true
      }
      val passesSearch = q.isEmpty() ||
        key.id.contains(q, ignoreCase = true) ||
        key.note.contains(q, ignoreCase = true) ||
        key.usedByDeviceName.contains(q, ignoreCase = true)
      passesFilter && passesSearch
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    item(key = "key_builder_header") {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Hour Presets Row
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Hours:", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = CyberViolet)
          listOf(1, 2, 6, 12, 24).forEach { h ->
            val selected = parsedDays == 0 && parsedHours == h
            DurationPresetChip("${h}H", selected, CyberViolet, Color.White) {
              daysText = "0"; hoursText = h.toString()
            }
          }
          Text("Days:", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = RoyalGold, modifier = Modifier.padding(start = 4.dp))
          listOf(1, 3, 7, 15, 30).forEach { d ->
            val selected = parsedDays == d && parsedHours == 0
            DurationPresetChip("${d}D", selected, RoyalGold, OnRoyalGold) {
              daysText = d.toString(); hoursText = "0"
            }
          }
        }

        // Users Presets Row
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Users:", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = ElectricCyan)
          listOf(1, 5, 10, 25, 50, 100, 500).forEach { u ->
            DurationPresetChip("${u}U", parsedMaxUsers == u && maxUsersText == u.toString(), ElectricCyan, Color(0xFF041418)) {
              maxUsersText = u.toString()
            }
          }
        }

        // Days + Hours + Users Numeric Inputs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = daysText,
            onValueChange = { daysText = it.filter { ch -> ch.isDigit() }.take(3) },
            singleLine = true,
            label = { Text("Days", fontSize = 10.5.sp) },
            textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(0.9f).testTag("admin_key_days_input"),
          )
          OutlinedTextField(
            value = hoursText,
            onValueChange = { hoursText = it.filter { ch -> ch.isDigit() }.take(4) },
            singleLine = true,
            label = { Text("Hours", fontSize = 10.5.sp) },
            textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(0.9f).testTag("admin_key_hours_input"),
          )
          OutlinedTextField(
            value = maxUsersText,
            onValueChange = { maxUsersText = it.filter { ch -> ch.isDigit() }.take(5) },
            singleLine = true,
            label = { Text("Users", fontSize = 10.5.sp) },
            textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("admin_key_users_input"),
          )
        }

        // Computed Duration Preview Pill
        Surface(
          color = ImperialGoldBright.copy(alpha = 0.12f),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(0.9.dp, RoyalGold.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              Icon(AppIcons.AccessTime, contentDescription = null, tint = ImperialGoldBright, modifier = Modifier.size(14.dp))
              Text("Key Duration: $formattedTargetDuration ($totalValidityHours hrs)", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ImperialGoldBright)
            }
            Text("Slots: $parsedMaxUsers", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = ElectricCyan)
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = keyPrefix,
            onValueChange = { keyPrefix = it.uppercase().filter { ch -> ch in 'A'..'Z' || ch in '0'..'9' }.take(12) },
            singleLine = true,
            label = { Text("Prefix", fontSize = 10.5.sp) },
            placeholder = { Text("ARIYAN", fontSize = 11.sp) },
            textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(0.75f),
          )
          OutlinedTextField(
            value = customKey,
            onValueChange = { customKey = it },
            singleLine = true,
            label = { Text("Custom Key (Opt)", fontSize = 10.5.sp) },
            textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.15f).testTag("admin_custom_key_input"),
          )
          OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            singleLine = true,
            label = { Text("Buyer / Note", fontSize = 10.5.sp) },
            textStyle = TextStyle(fontSize = 12.sp),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f),
          )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              onCreateKey(customKey.trim(), keyPrefix.ifBlank { "ARIYAN" }, totalValidityHours, parsedMaxUsers, note.trim())
              customKey = ""; note = ""
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = OnRoyalGold),
            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_create_key_button"),
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Create $formattedTargetDuration Key", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
          }

          OutlinedButton(
            onClick = {
              onBulkCreateKeys(5, keyPrefix.ifBlank { "ARIYAN" }, totalValidityHours, parsedMaxUsers, note.trim())
              note = ""
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.2.dp, ElectricCyan),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_bulk_create_button"),
          ) {
            Icon(AppIcons.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Bulk +5 Keys", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            placeholder = { Text("Search key, note, or device…", fontSize = 11.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = ElectricCyan) },
            textStyle = TextStyle(fontSize = 11.5.sp),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f),
          )
          if (openKeys.isNotEmpty()) {
            OutlinedButton(
              onClick = {
                copyAdminText(context, "Open VIP Keys", openKeys.joinToString("\n") { it.id })
                lastCopiedId = "__ALL__"
                onShowNotice("Copied ${openKeys.size} open keys to clipboard.")
              },
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.65f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
              contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
              modifier = Modifier.height(48.dp),
            ) {
              Icon(if (lastCopiedId == "__ALL__") Icons.Default.Check else AppIcons.ContentCopy, contentDescription = "Copy all open keys", modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("Copy (${openKeys.size})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
          }
          if (adminKeys.isNotEmpty()) {
            OutlinedButton(
              onClick = {
                val report = buildString {
                  appendLine("ARIYAN GLORY PRO - VIP KEY INVENTORY (${adminKeys.size} keys)")
                  adminKeys.forEach { k ->
                    val status = if (!k.active) "OFF" else if (k.isSlotsExhausted) "FULL" else "OPEN"
                    appendLine("${k.id} | $status | ${k.formattedDuration} | ${k.effectiveUsedCount}/${k.effectiveMaxUsers} users | ${k.note}")
                  }
                }
                copyAdminText(context, "VIP Inventory Report", report)
                onShowNotice("Exported ${adminKeys.size}-key inventory report to clipboard.")
              },
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.65f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalGold),
              contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
              modifier = Modifier.height(48.dp),
            ) {
              Text("Export", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("All", "Open", "Full", "Disabled").forEachIndexed { idx, label ->
            val sel = filterMode == idx
            Surface(
              onClick = { filterMode = idx },
              shape = RoundedCornerShape(999.dp),
              color = if (sel) ElectricCyan.copy(alpha = 0.2f) else Color.Transparent,
              border = BorderStroke(1.dp, if (sel) ElectricCyan else MaterialTheme.colorScheme.outline),
            ) {
              Text(label, style = MaterialTheme.typography.labelSmall, color = if (sel) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
          }
        }
      }
    }

    if (filteredKeys.isEmpty()) {
      item(key = "no_keys_empty") {
        Text("No VIP keys matching filter yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
      }
    } else {
      items(items = filteredKeys, key = { it.id }) { keyDoc ->
        val statusColor = when { !keyDoc.active -> SignalCrimson; keyDoc.isSlotsExhausted -> SignalAmber; else -> NeonEmerald }
        val statusText = when { !keyDoc.active -> "OFF"; keyDoc.isSlotsExhausted -> "FULL"; else -> keyDoc.formattedDuration }
        val quotaLabel = "${keyDoc.effectiveUsedCount}/${keyDoc.effectiveMaxUsers} Users · ${keyDoc.formattedDuration}"

        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    text = keyDoc.id,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = RoyalGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { copyAdminText(context, "VIP Key", keyDoc.id); lastCopiedId = keyDoc.id },
                  )
                  Surface(color = statusColor.copy(alpha = 0.16f), shape = RoundedCornerShape(999.dp)) {
                    Text(statusText, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = statusColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                  }
                }
                val sub = buildString {
                  append(quotaLabel)
                  if (keyDoc.note.isNotBlank()) append(" · ${keyDoc.note}")
                  else if (keyDoc.usedByDeviceName.isNotBlank()) append(" · ${keyDoc.usedByDeviceName}")
                }
                Text(sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              IconButton(onClick = { copyAdminText(context, "VIP Key", keyDoc.id); lastCopiedId = keyDoc.id }, modifier = Modifier.size(36.dp)) {
                Icon(if (lastCopiedId == keyDoc.id) Icons.Default.Check else AppIcons.ContentCopy, contentDescription = "Copy key", tint = if (lastCopiedId == keyDoc.id) NeonEmerald else ElectricCyan, modifier = Modifier.size(16.dp))
              }
              Switch(checked = keyDoc.active, onCheckedChange = { onToggleKey(keyDoc.id, it) }, colors = SwitchDefaults.colors(checkedThumbColor = OnRoyalGold, checkedTrackColor = RoyalGold))
              IconButton(onClick = { onDeleteKey(keyDoc.id) }, modifier = Modifier.size(36.dp)) {
                Icon(AppIcons.DeleteOutline, contentDescription = "Delete key", tint = SignalCrimson, modifier = Modifier.size(17.dp))
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState())) {
              KeyBoostPill("+1H", CyberViolet) { onExtendKeyHours(keyDoc.id, 1) }
              KeyBoostPill("+6H", CyberViolet) { onExtendKeyHours(keyDoc.id, 6) }
              KeyBoostPill("+1D", ElectricCyan) { onExtendKeyHours(keyDoc.id, 24) }
              KeyBoostPill("+7D", RoyalGold) { onExtendKeyHours(keyDoc.id, 168) }
              KeyBoostPill("+5 Users", NeonEmerald) { onIncreaseKeySlots(keyDoc.id, 5) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DurationPresetChip(label: String, selected: Boolean, accent: Color, selectedText: Color, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(999.dp),
    color = if (selected) accent else MaterialTheme.colorScheme.surfaceContainerLowest,
    border = BorderStroke(1.dp, if (selected) accent else accent.copy(alpha = 0.35f)),
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (selected) selectedText else accent, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
  }
}

@Composable
private fun KeyBoostPill(label: String, accent: Color, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(999.dp),
    color = accent.copy(alpha = 0.14f),
    border = BorderStroke(0.8.dp, accent.copy(alpha = 0.5f)),
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold), color = accent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
  }
}
