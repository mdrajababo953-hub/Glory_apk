package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.firebase.GlobalAppConfigRecord
import com.example.firebase.VipAndPresenceRepository
import com.example.firebase.VipFreePostRecord
import com.example.firebase.VipKeyRecord
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCrimson

internal fun copyAdminText(context: Context, label: String, text: String) {
  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
internal fun AdminOverviewTab(
  adminKeys: List<VipKeyRecord>,
  usersCount: Int,
  blockedCount: Int,
  lockedCount: Int,
  globalConfig: GlobalAppConfigRecord,
  onUpdateGlobalConfig: (GlobalAppConfigRecord) -> Unit,
) {
  val totalRedemptions = adminKeys.sumOf { it.effectiveUsedCount }

  var maintenance by remember(globalConfig.maintenanceMode) { mutableStateOf(globalConfig.maintenanceMode) }
  var maintenanceMsg by remember(globalConfig.maintenanceMessage) { mutableStateOf(globalConfig.maintenanceMessage) }
  var vipOnly by remember(globalConfig.vipOnlyLaunch) { mutableStateOf(globalConfig.vipOnlyLaunch) }
  var inputLocked by remember(globalConfig.terminalInputLocked) { mutableStateOf(globalConfig.terminalInputLocked) }
  var blockRedemptions by remember(globalConfig.blockNewRedemptions) { mutableStateOf(globalConfig.blockNewRedemptions) }
  var allowDismissUpdate by remember(globalConfig.allowDismissUpdate) { mutableStateOf(globalConfig.allowDismissUpdate) }
  var forceUpdateTitle by remember(globalConfig.forceUpdateTitle) { mutableStateOf(globalConfig.forceUpdateTitle) }
  var announcement by remember(globalConfig.announcement) { mutableStateOf(globalConfig.announcement) }
  var bannerAccent by remember(globalConfig.bannerAccent) { mutableStateOf(globalConfig.bannerAccent.ifBlank { "GOLD" }) }
  var forceUpdateUrl by remember(globalConfig.forceUpdateUrl) { mutableStateOf(globalConfig.forceUpdateUrl) }
  var supportUrl by remember(globalConfig.supportUrl) { mutableStateOf(globalConfig.supportUrl) }
  var channelUrl by remember(globalConfig.channelUrl) { mutableStateOf(globalConfig.channelUrl) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      MetricMiniCard("Total Keys", adminKeys.size.toString(), NeonEmerald, Modifier.weight(1f))
      MetricMiniCard("Users", usersCount.toString(), ElectricCyan, Modifier.weight(1f))
      MetricMiniCard("Uses", totalRedemptions.toString(), RoyalGold, Modifier.weight(1f))
      MetricMiniCard("Blocked", (blockedCount + lockedCount).toString(), SignalCrimson, Modifier.weight(1f))
    }

    // Quick Mode Presets Bar
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      PresetActionChip("Public Open", NeonEmerald) {
        maintenance = false; vipOnly = false; inputLocked = false; blockRedemptions = false
        onUpdateGlobalConfig(
          globalConfig.copy(
            maintenanceMode = false,
            vipOnlyLaunch = false,
            terminalInputLocked = false,
            blockNewRedemptions = false,
          ),
        )
      }
      PresetActionChip("VIP Only", RoyalGold) {
        maintenance = false; vipOnly = true
        onUpdateGlobalConfig(globalConfig.copy(maintenanceMode = false, vipOnlyLaunch = true))
      }
      PresetActionChip("Emergency Lock", SignalCrimson) {
        maintenance = true; inputLocked = true; blockRedemptions = true
        onUpdateGlobalConfig(
          globalConfig.copy(maintenanceMode = true, terminalInputLocked = true, blockNewRedemptions = true),
        )
      }
      PresetActionChip("Clear Banner", ElectricCyan) {
        announcement = ""
        onUpdateGlobalConfig(globalConfig.copy(announcement = ""))
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.42f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(AppIcons.Campaign, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(16.dp))
          Text("Runtime Gates & Access Controls", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = RoyalGold)
        }

        ControlSwitchRow("Maintenance Mode", "Pause launches for non-admin users", maintenance, { maintenance = it }, SignalCrimson, Color.White)
        OutlinedTextField(
          value = maintenanceMsg,
          onValueChange = { maintenanceMsg = it.take(200) },
          singleLine = true,
          label = { Text("Custom Maintenance Notice", fontSize = 11.sp) },
          placeholder = { Text("Server upgrade in progress. Please check back soon…", fontSize = 11.sp) },
          textStyle = TextStyle(fontSize = 12.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        ControlSwitchRow("VIP-Only Gate", "Require active VIP key to launch Python runtime", vipOnly, { vipOnly = it }, RoyalGold, OnRoyalGold)
        ControlSwitchRow("Terminal Input Lock", "Disable command bar & quick inputs for non-admin users", inputLocked, { inputLocked = it }, SignalAmber, Color(0xFF1F1200))
        ControlSwitchRow("Pause Key Redemptions", "Block claiming new VIP key slots while keeping active VIPs live", blockRedemptions, { blockRedemptions = it }, SignalAmber, Color(0xFF1F1200))

        OutlinedTextField(
          value = announcement,
          onValueChange = { announcement = it.take(300) },
          singleLine = true,
          label = { Text("Live Announcement Banner", fontSize = 11.sp) },
          placeholder = { Text("Optional top banner shown to all users…", fontSize = 11.sp) },
          textStyle = TextStyle(fontSize = 12.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Accent:", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = ElectricCyan)
          listOf("GOLD", "CYAN", "EMERALD", "CRIMSON").forEach { accentName ->
            val selected = bannerAccent.equals(accentName, ignoreCase = true)
            val color = when (accentName) {
              "CYAN" -> ElectricCyan
              "EMERALD" -> NeonEmerald
              "CRIMSON" -> SignalCrimson
              else -> RoyalGold
            }
            Surface(
              onClick = { bannerAccent = accentName },
              shape = RoundedCornerShape(999.dp),
              color = if (selected) color else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, if (selected) color else color.copy(alpha = 0.4f)),
              modifier = Modifier.height(32.dp),
            ) {
              Row(modifier = Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(accentName, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (selected) Color(0xFF060910) else color)
              }
            }
          }
        }
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(AppIcons.RocketLaunch, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
          Text("Updates, Community & Support Links", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = ElectricCyan)
        }

        OutlinedTextField(
          value = forceUpdateUrl,
          onValueChange = { forceUpdateUrl = it.take(500) },
          singleLine = true,
          label = { Text("Update / Download Link URL", fontSize = 11.sp) },
          placeholder = { Text("https://t.me/...", fontSize = 11.sp) },
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_force_update_input"),
        )
        OutlinedTextField(
          value = forceUpdateTitle,
          onValueChange = { forceUpdateTitle = it.take(80) },
          singleLine = true,
          label = { Text("Custom Update Dialog Title (Optional)", fontSize = 11.sp) },
          placeholder = { Text("e.g. Version 2.5 Mandatory Update", fontSize = 11.sp) },
          textStyle = TextStyle(fontSize = 12.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        ControlSwitchRow("Allow Dismissing Update", "Turn OFF to enforce a hard non-closable update dialog", allowDismissUpdate, { allowDismissUpdate = it }, NeonEmerald, Color(0xFF041410))

        OutlinedTextField(
          value = channelUrl,
          onValueChange = { channelUrl = it.take(500) },
          singleLine = true,
          label = { Text("Official Channel URL (VIP Lounge)", fontSize = 11.sp) },
          placeholder = { Text("https://t.me/your_channel", fontSize = 11.sp) },
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = supportUrl,
          onValueChange = { supportUrl = it.take(500) },
          singleLine = true,
          label = { Text("Admin Support Contact URL", fontSize = 11.sp) },
          placeholder = { Text("https://t.me/admin_support", fontSize = 11.sp) },
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_support_url_input"),
        )

        Button(
          onClick = {
            onUpdateGlobalConfig(
              globalConfig.copy(
                maintenanceMode = maintenance,
                maintenanceMessage = maintenanceMsg.trim().take(200),
                vipOnlyLaunch = vipOnly,
                terminalInputLocked = inputLocked,
                blockNewRedemptions = blockRedemptions,
                allowDismissUpdate = allowDismissUpdate,
                forceUpdateTitle = forceUpdateTitle.trim().take(80),
                announcement = announcement.trim().take(300),
                bannerAccent = bannerAccent,
                forceUpdateUrl = forceUpdateUrl.trim().take(500),
                supportUrl = supportUrl.trim().take(500),
                channelUrl = channelUrl.trim().take(500),
              ),
            )
          },
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = OnRoyalGold),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_config_button"),
        ) {
          Text("Save & Broadcast Command Settings", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        }
      }
    }

    Spacer(modifier = Modifier.height(12.dp))
  }
}

@Composable
private fun PresetActionChip(label: String, accent: Color, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(999.dp),
    color = accent.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    modifier = Modifier.height(34.dp),
  ) {
    Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = accent)
    }
  }
}

@Composable
private fun ControlSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  activeTrack: Color,
  activeThumb: Color,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
      Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedThumbColor = activeThumb, checkedTrackColor = activeTrack))
  }
}

@Composable
private fun MetricMiniCard(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(vertical = 10.dp, horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(value, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = accent)
      Text(title, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
  }
}

@Composable
internal fun AdminFreePostTab(
  currentPost: VipFreePostRecord,
  onPublishPost: (enabled: Boolean, title: String, content: String, linkUrl: String) -> Unit,
) {
  val context = LocalContext.current
  var enabled by remember(currentPost.enabled) { mutableStateOf(currentPost.enabled) }
  var title by remember(currentPost.title) { mutableStateOf(currentPost.title.ifBlank { "vip key free" }) }
  var content by remember(currentPost.content) { mutableStateOf(currentPost.content) }
  var linkUrl by remember(currentPost.linkUrl) { mutableStateOf(currentPost.linkUrl) }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      PresetActionChip("Free Trial Drop", NeonEmerald) {
        title = "vip key free"
        content = "Free 2H Trial Key: TRIAL-FREE-2026\nTap 'goo' below for more daily keys!"
      }
      PresetActionChip("Channel Notice", ElectricCyan) {
        title = "vip key free"
        content = "Daily fresh VIP keys posted inside our Official Telegram Channel!"
      }
      if (VipAndPresenceRepository.sanitizeHttpUrl(linkUrl).isNotEmpty()) {
        PresetActionChip("Test Link", RoyalGold) {
          val safe = VipAndPresenceRepository.sanitizeHttpUrl(linkUrl)
          if (safe.isNotEmpty()) {
            try {
              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safe)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
          }
        }
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.4f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Show 'vip key free' Banner in VIP Sheet", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = NeonEmerald, modifier = Modifier.weight(1f))
          Switch(checked = enabled, onCheckedChange = { enabled = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041410), checkedTrackColor = NeonEmerald))
        }

        OutlinedTextField(
          value = title,
          onValueChange = { title = it.take(100) },
          singleLine = true,
          label = { Text("Post Headline", fontSize = 11.5.sp) },
          textStyle = TextStyle(fontSize = 12.5.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_post_title_input"),
        )
        OutlinedTextField(
          value = content,
          onValueChange = { content = it.take(1000) },
          minLines = 2,
          maxLines = 4,
          label = { Text("Free Key / Announcement Text", fontSize = 11.5.sp) },
          placeholder = { Text("Enter free VIP key or announcement visible to everyone inside VIP modal…", fontSize = 11.sp) },
          leadingIcon = { Icon(AppIcons.Key, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(18.dp)) },
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_post_content_input"),
        )
        OutlinedTextField(
          value = linkUrl,
          onValueChange = { linkUrl = it.take(500) },
          singleLine = true,
          label = { Text("External Link URL (Optional · shows 'goo' button)", fontSize = 11.5.sp) },
          placeholder = { Text("https://...", fontSize = 11.5.sp) },
          leadingIcon = { Icon(AppIcons.Link, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp)) },
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_post_link_input"),
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = { onPublishPost(true, title.trim().ifBlank { "vip key free" }, content.trim(), linkUrl.trim()) },
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = Color(0xFF041410)),
            modifier = Modifier.weight(1.2f).height(48.dp).testTag("admin_post_publish_button"),
          ) {
            Text("Publish Free Post", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold))
          }
          OutlinedButton(
            onClick = { enabled = false; onPublishPost(false, title.trim(), content.trim(), linkUrl.trim()) },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, SignalCrimson),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalCrimson),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(0.9f).height(48.dp).testTag("admin_post_hide_button"),
          ) {
            Icon(AppIcons.VisibilityOff, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Hide Post", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
          }
        }
      }
    }

    val previewPost = VipFreePostRecord(enabled = enabled && (content.isNotBlank() || linkUrl.isNotBlank()), title = title.ifBlank { "vip key free" }, content = content, linkUrl = linkUrl)
    if (previewPost.hasVisiblePost) {
      VipFreePostBannerCard(post = previewPost, copied = false, onCopyContent = {}, onGooClick = {})
    }
    Spacer(modifier = Modifier.height(12.dp))
  }
}
