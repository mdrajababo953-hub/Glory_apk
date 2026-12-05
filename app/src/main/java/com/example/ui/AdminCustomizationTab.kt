package com.example.ui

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.firebase.GlobalAppConfigRecord
import com.example.ui.theme.CyberViolet
import com.example.ui.theme.DeepGoldSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ImperialGoldBright
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCrimson

@Composable
internal fun AdminCustomizationTab(
  globalConfig: GlobalAppConfigRecord,
  onSaveConfig: (GlobalAppConfigRecord) -> Unit,
  onResetDefaults: () -> Unit,
) {
  var appTitleOverride by remember(globalConfig.appTitleOverride) { mutableStateOf(globalConfig.appTitleOverride) }
  var appSubtitleOverride by remember(globalConfig.appSubtitleOverride) { mutableStateOf(globalConfig.appSubtitleOverride) }
  var compactHeaderMode by remember(globalConfig.compactHeaderMode) { mutableStateOf(globalConfig.compactHeaderMode) }
  var terminalFontSizeSp by remember(globalConfig.terminalFontSizeSp) { mutableIntStateOf(globalConfig.terminalFontSizeSp.coerceIn(8, 16)) }
  var maxTerminalLines by remember(globalConfig.maxTerminalLines) { mutableIntStateOf(globalConfig.maxTerminalLines.coerceIn(60, 2000)) }
  var autoClearTopLogs by remember(globalConfig.autoClearTopLogs) { mutableStateOf(globalConfig.autoClearTopLogs) }
  var terminalLineSpacing by remember(globalConfig.terminalLineSpacing) { mutableStateOf(globalConfig.terminalLineSpacing.ifBlank { "NORMAL" }) }
  var showLineNumbers by remember(globalConfig.showLineNumbers) { mutableStateOf(globalConfig.showLineNumbers) }
  var terminalWordWrap by remember(globalConfig.terminalWordWrap) { mutableStateOf(globalConfig.terminalWordWrap) }
  var showCopyLogBtn by remember(globalConfig.showCopyLogBtn) { mutableStateOf(globalConfig.showCopyLogBtn) }
  var confirmDeleteAccount by remember(globalConfig.confirmDeleteAccount) { mutableStateOf(globalConfig.confirmDeleteAccount) }
  var lightingMode by remember(globalConfig.lightingMode) { mutableStateOf(globalConfig.lightingMode.ifBlank { "STANDARD" }) }
  var vipWingsEnabled by remember(globalConfig.vipWingsEnabled) { mutableStateOf(globalConfig.vipWingsEnabled) }
  var vipWelcomeNote by remember(globalConfig.vipWelcomeNote) { mutableStateOf(globalConfig.vipWelcomeNote) }
  var macro1Label by remember(globalConfig.macro1Label) { mutableStateOf(globalConfig.macro1Label.ifBlank { "Input 1" }) }
  var macro1Command by remember(globalConfig.macro1Command) { mutableStateOf(globalConfig.macro1Command.ifBlank { "1" }) }
  var macro2Label by remember(globalConfig.macro2Label) { mutableStateOf(globalConfig.macro2Label.ifBlank { "Input 2" }) }
  var macro2Command by remember(globalConfig.macro2Command) { mutableStateOf(globalConfig.macro2Command.ifBlank { "2" }) }
  var autoScrollTerminal by remember(globalConfig.autoScrollTerminal) { mutableStateOf(globalConfig.autoScrollTerminal) }
  var autoClearOnRestart by remember(globalConfig.autoClearOnRestart) { mutableStateOf(globalConfig.autoClearOnRestart) }
  var allowFloatingWindow by remember(globalConfig.allowFloatingWindow) { mutableStateOf(globalConfig.allowFloatingWindow) }
  var showQuickMacros by remember(globalConfig.showQuickMacros) { mutableStateOf(globalConfig.showQuickMacros) }
  var showDeleteAccountBtn by remember(globalConfig.showDeleteAccountBtn) { mutableStateOf(globalConfig.showDeleteAccountBtn) }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 1. Branding & Header Studio
    StudioSectionCard("Branding & Header Studio", AppIcons.Palette, RoyalGold) {
      OutlinedTextField(
        value = appTitleOverride,
        onValueChange = { appTitleOverride = it.take(40) },
        singleLine = true,
        label = { Text("Custom Header Title", fontSize = 11.sp) },
        placeholder = { Text("ARIYAN GLORY PRO", fontSize = 11.sp) },
        textStyle = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("studio_title_input"),
      )
      OutlinedTextField(
        value = appSubtitleOverride,
        onValueChange = { appSubtitleOverride = it.take(60) },
        singleLine = true,
        label = { Text("Custom Header Subtitle", fontSize = 11.sp) },
        placeholder = { Text("Optional status tagline under title…", fontSize = 11.sp) },
        textStyle = TextStyle(fontSize = 12.sp),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("studio_subtitle_input"),
      )
      StudioSwitchRow("Compact Header Mode", "Slim top bar padding & avatar size", compactHeaderMode, { compactHeaderMode = it }, ElectricCyan, Color(0xFF041418))

      Surface(
        color = DeepGoldSurface.copy(alpha = 0.65f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compactHeaderMode) 6.dp else 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(appTitleOverride.trim().ifBlank { "ARIYAN GLORY PRO" }, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = ImperialGoldBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (appSubtitleOverride.isNotBlank()) {
              Text(appSubtitleOverride.trim(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = ElectricCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          Surface(color = NeonEmerald.copy(alpha = 0.16f), shape = RoundedCornerShape(999.dp), border = BorderStroke(0.8.dp, NeonEmerald.copy(alpha = 0.55f))) {
            Text("V5 ENGINE", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = NeonEmerald, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
          }
        }
      }
    }

    // 2. Terminal & Console Engine Studio
    StudioSectionCard("Terminal & Console Studio", AppIcons.Tune, ElectricCyan) {
      Text("Console Font Size (${terminalFontSizeSp}sp)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = ElectricCyan)
      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(8, 9, 10, 11, 12, 14, 16).forEach { spVal ->
          ChipSelector("${spVal}sp", terminalFontSizeSp == spVal, ElectricCyan, Color(0xFF041418)) { terminalFontSizeSp = spVal }
        }
      }

      Text("Line Spacing ($terminalLineSpacing)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = NeonEmerald)
      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("COMPACT", "NORMAL", "RELAXED").forEach { sp ->
          ChipSelector(sp, terminalLineSpacing.equals(sp, true), NeonEmerald, Color(0xFF041410)) { terminalLineSpacing = sp }
        }
      }

      Text("Max Scrollback Buffer ($maxTerminalLines lines)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = RoyalGold)
      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(80, 120, 200, 350).forEach { linesVal ->
          ChipSelector("$linesVal", maxTerminalLines == linesVal, RoyalGold, OnRoyalGold) { maxTerminalLines = linesVal }
        }
      }

      Surface(color = Color(0xFF070A12), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)), modifier = Modifier.fillMaxWidth()) {
        val prefix = if (showLineNumbers) "001 | " else ""
        Text(
          text = "$prefix$ python main.py --wrap=${terminalWordWrap} # ${terminalFontSizeSp}sp",
          fontFamily = JetBrainsMonoFamily,
          fontSize = terminalFontSizeSp.coerceIn(8, 16).sp,
          lineHeight = (terminalFontSizeSp.coerceIn(8, 16) + 4).sp,
          color = NeonEmerald,
          modifier = Modifier.padding(10.dp),
        )
      }

      StudioSwitchRow("Auto-Clear Top Logs (Lag-Free)", "Automatically trim oldest top lines to keep live output crisp & fast", autoClearTopLogs, { autoClearTopLogs = it }, ElectricCyan, Color(0xFF041418))
      StudioSwitchRow("Show Line Numbers", "Prefix console lines with 001, 002 index numbers", showLineNumbers, { showLineNumbers = it }, ElectricCyan, Color(0xFF041418))
      StudioSwitchRow("Console Word Wrap", "Wrap long lines inside terminal instead of horizontal scroll", terminalWordWrap, { terminalWordWrap = it }, RoyalGold, OnRoyalGold)
      StudioSwitchRow("Show 1-Tap Copy Log", "Expose Copy Console Log button in terminal header", showCopyLogBtn, { showCopyLogBtn = it }, NeonEmerald, Color(0xFF041410))
      StudioSwitchRow("Auto-Scroll Output", "Automatically follow newest log lines", autoScrollTerminal, { autoScrollTerminal = it }, NeonEmerald, Color(0xFF041410))
      StudioSwitchRow("Auto-Clear on Restart", "Wipe old console output when restarting Python", autoClearOnRestart, { autoClearOnRestart = it }, SignalAmber, Color(0xFF1F1200))
    }

    // 3. Royal VIP Wings, Lighting & Macros Studio
    StudioSectionCard("VIP Wings, Lighting & Custom Macros", AppIcons.AutoAwesome, CyberViolet) {
      Text("RGB Lighting Intensity ($lightingMode)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = CyberViolet)
      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("OFF", "SUBTLE", "STANDARD", "TURBO").forEach { mode ->
          val accent = when (mode) { "TURBO" -> NeonEmerald; "STANDARD" -> RoyalGold; "SUBTLE" -> ElectricCyan; else -> SignalAmber }
          ChipSelector(mode, lightingMode.equals(mode, true), accent, Color(0xFF050912)) { lightingMode = mode }
        }
      }
      StudioSwitchRow("Animated Dual VIP Wings", "Render animated Royal Cyber-Angel wings in VIP Portal & Engine", vipWingsEnabled, { vipWingsEnabled = it }, RoyalGold, OnRoyalGold)
      OutlinedTextField(
        value = vipWelcomeNote,
        onValueChange = { vipWelcomeNote = it.take(160) },
        singleLine = true,
        label = { Text("VIP Lounge Welcome Note (Optional)", fontSize = 11.sp) },
        placeholder = { Text("Welcome to Royal VIP Lounge!", fontSize = 11.sp) },
        textStyle = TextStyle(fontSize = 12.sp),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      StudioSwitchRow("Show VIP Quick Macros", "Display quick command pills in VIP Engine bar", showQuickMacros, { showQuickMacros = it }, RoyalGold, OnRoyalGold)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(value = macro1Label, onValueChange = { macro1Label = it.take(24) }, singleLine = true, label = { Text("Macro 1 Label", fontSize = 10.5.sp) }, textStyle = TextStyle(fontSize = 11.5.sp), shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = macro1Command, onValueChange = { macro1Command = it.take(64) }, singleLine = true, label = { Text("Macro 1 Cmd", fontSize = 10.5.sp) }, textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp), shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(value = macro2Label, onValueChange = { macro2Label = it.take(24) }, singleLine = true, label = { Text("Macro 2 Label", fontSize = 10.5.sp) }, textStyle = TextStyle(fontSize = 11.5.sp), shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
        OutlinedTextField(value = macro2Command, onValueChange = { macro2Command = it.take(64) }, singleLine = true, label = { Text("Macro 2 Cmd", fontSize = 10.5.sp) }, textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp), shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
      }
    }

    // 4. Workspace Safety Toggles
    StudioSectionCard("Workspace Safety & Overlay Toggles", AppIcons.Bolt, NeonEmerald) {
      StudioSwitchRow("Allow Floating PiP Window", "Enable floating terminal corner button & background overlay", allowFloatingWindow, { allowFloatingWindow = it }, NeonEmerald, Color(0xFF041410))
      StudioSwitchRow("Show Account Reset Button", "Expose accounts-wipe button in console header", showDeleteAccountBtn, { showDeleteAccountBtn = it }, SignalCrimson, Color.White)
      StudioSwitchRow("Confirm Account Deletion", "Ask user confirmation before wiping accounts file", confirmDeleteAccount, { confirmDeleteAccount = it }, SignalAmber, Color(0xFF1F1200))
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = {
          onSaveConfig(
            globalConfig.copy(
              appTitleOverride = appTitleOverride.trim().take(40),
              appSubtitleOverride = appSubtitleOverride.trim().take(60),
              compactHeaderMode = compactHeaderMode,
              showLiveCounter = false,
              terminalFontSizeSp = terminalFontSizeSp.coerceIn(8, 16),
              maxTerminalLines = maxTerminalLines.coerceIn(60, 2000),
              autoClearTopLogs = autoClearTopLogs,
              terminalLineSpacing = terminalLineSpacing,
              showLineNumbers = showLineNumbers,
              terminalWordWrap = terminalWordWrap,
              showCopyLogBtn = showCopyLogBtn,
              confirmDeleteAccount = confirmDeleteAccount,
              lightingMode = lightingMode,
              vipWingsEnabled = vipWingsEnabled,
              vipWelcomeNote = vipWelcomeNote.trim().take(160),
              macro1Label = macro1Label.trim().ifBlank { "Input 1" }.take(24),
              macro1Command = macro1Command.trim().ifBlank { "1" }.take(64),
              macro2Label = macro2Label.trim().ifBlank { "Input 2" }.take(24),
              macro2Command = macro2Command.trim().ifBlank { "2" }.take(64),
              autoScrollTerminal = autoScrollTerminal,
              autoClearOnRestart = autoClearOnRestart,
              allowFloatingWindow = allowFloatingWindow,
              showQuickMacros = showQuickMacros,
              showDeleteAccountBtn = showDeleteAccountBtn,
            ),
          )
        },
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = OnRoyalGold),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.weight(1.3f).height(48.dp).testTag("studio_apply_button"),
      ) {
        Icon(AppIcons.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Apply Studio Settings", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
      }
      OutlinedButton(
        onClick = onResetDefaults,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, SignalAmber),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalAmber),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
        modifier = Modifier.weight(0.9f).height(48.dp).testTag("studio_reset_button"),
      ) {
        Icon(AppIcons.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Reset Defaults", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
      }
    }
    Spacer(modifier = Modifier.height(16.dp))
  }
}

@Composable
private fun StudioSectionCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Color, content: @Composable () -> Unit) {
  Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)), modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
        Text(title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = accent)
      }
      content()
    }
  }
}

@Composable
private fun StudioSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, activeTrack: Color, activeThumb: Color) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
      Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedThumbColor = activeThumb, checkedTrackColor = activeTrack))
  }
}

@Composable
private fun ChipSelector(label: String, selected: Boolean, accent: Color, selectedText: Color, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(999.dp),
    color = if (selected) accent else MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, if (selected) accent else accent.copy(alpha = 0.35f)),
    modifier = Modifier.height(34.dp),
  ) {
    Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (selected) selectedText else accent)
    }
  }
}
