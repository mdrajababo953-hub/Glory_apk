package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import com.example.R
import com.example.firebase.VipAccessState
import com.example.firebase.VipFreePostRecord
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CyberViolet
import com.example.ui.theme.DeepGoldSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GoldSpecularBorder
import com.example.ui.theme.ImperialGoldBright
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianGoldGlass
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalAmber
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalCrimson

@Composable
internal fun VipAccessDialog(
  vipState: VipAccessState,
  vipErrorMessage: String?,
  vipFreePost: VipFreePostRecord,
  isSyncing: Boolean = false,
  vipWingsEnabled: Boolean = true,
  vipWelcomeNote: String = "",
  supportUrl: String = "",
  channelUrl: String = "",
  rgbSweepBrush: Brush,
  rgbAngle: Float,
  onClearError: () -> Unit,
  onActivateKey: (String) -> Unit,
  onSyncStatus: () -> Unit = {},
  onOpenFreePostLink: (String) -> Unit,
  onOpenSupportUrl: (String) -> Unit = {},
  onOpenChannelUrl: (String) -> Unit = {},
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var keyInput by remember { mutableStateOf("") }
  var localEmptyError by remember { mutableStateOf<String?>(null) }
  var copiedKey by remember { mutableStateOf(false) }
  var copiedReceipt by remember { mutableStateOf(false) }
  var copiedPostContent by remember { mutableStateOf(false) }
  val emptyMsg = stringResource(R.string.vip_empty_key)

  val displayError = localEmptyError ?: vipErrorMessage

  val verifyAttempt: () -> Unit = {
    if (keyInput.isBlank()) {
      localEmptyError = emptyMsg
    } else {
      localEmptyError = null
      onClearError()
      onActivateKey(keyInput.trim())
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(26.dp),
      color = Color(0xFF080A12),
      border = BorderStroke(2.dp, rgbSweepBrush),
      tonalElevation = 14.dp,
      shadowElevation = 28.dp,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 14.dp)
        .widthIn(max = 460.dp)
        .heightIn(max = 780.dp)
        .testTag("vip_access_dialog"),
    ) {
      Box(modifier = Modifier.fillMaxWidth()) {
        Image(
          painter = painterResource(R.drawable.img_vip_sovereign_backdrop_1796487892392),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .matchParentSize()
            .alpha(0.38f),
        )
        Box(
          modifier = Modifier
            .matchParentSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  RoyalAmber.copy(alpha = 0.22f),
                  ObsidianGoldGlass,
                  Color(0xF0060810),
                ),
              ),
            ),
        )

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 17.dp, vertical = 20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          VipAnimatedWingsCrest(
            isVipActive = vipState.vipActive,
            wingsEnabled = vipWingsEnabled,
            rgbSweepBrush = rgbSweepBrush,
            rgbAngle = rgbAngle,
          )

        Spacer(modifier = Modifier.height(6.dp))

        Surface(
          color = if (vipState.vipActive) NeonEmerald.copy(alpha = 0.16f) else RoyalAmber.copy(alpha = 0.16f),
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(
            1.dp,
            if (vipState.vipActive) NeonEmerald.copy(alpha = 0.55f) else RoyalGold.copy(alpha = 0.55f),
          ),
        ) {
          Text(
            text = stringResource(
              if (vipState.vipActive) R.string.vip_active_badge else R.string.vip_dialog_badge,
            ),
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 1.sp,
            ),
            color = if (vipState.vipActive) NeonEmerald else RoyalGold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = stringResource(
            if (vipState.vipActive) R.string.vip_active_title else R.string.vip_dialog_title,
          ),
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = if (vipState.vipActive) ImperialGoldBright else RoyalGold,
          textAlign = TextAlign.Center,
          modifier = Modifier.testTag("vip_dialog_title"),
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
          text = if (vipState.vipActive) {
            stringResource(R.string.vip_key_bound_note)
          } else {
            stringResource(R.string.vip_dialog_subtitle)
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        if (vipWelcomeNote.isNotBlank()) {
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            color = RoyalGold.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = AppIcons.AutoAwesome,
                contentDescription = null,
                tint = ImperialGoldBright,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = vipWelcomeNote,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ImperialGoldBright,
              )
            }
          }
        }

        if (vipFreePost.hasVisiblePost) {
          Spacer(modifier = Modifier.height(12.dp))
          VipFreePostBannerCard(
            post = vipFreePost,
            copied = copiedPostContent,
            onCopyContent = {
              copyText(context, "Free VIP Post", vipFreePost.content)
              copiedPostContent = true
            },
            onGooClick = { onOpenFreePostLink(vipFreePost.linkUrl) },
          )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (vipState.vipActive) {
          val totalSec = vipState.totalDurationSeconds.takeIf { it > 0L } ?: 86_400L
          val ratio = (vipState.remainingSeconds.toFloat() / totalSec.toFloat()).coerceIn(0.02f, 1f)

          Surface(
            color = Color(0xFF0B0D14),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, GoldSpecularBorder),
            shadowElevation = 16.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Box(modifier = Modifier.fillMaxWidth()) {
              Image(
                painter = painterResource(R.drawable.img_vip_lounge_card_1796487891749),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .matchParentSize()
                  .alpha(0.68f),
              )
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .background(
                    Brush.verticalGradient(
                      colors = listOf(
                        Color(0x55120D05),
                        Color(0xBB070910),
                      ),
                    ),
                  )
                  .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "SOVEREIGN VIP PASS",
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.ExtraBold,
                      letterSpacing = 1.4.sp,
                      fontSize = 9.5.sp,
                    ),
                    color = ChampagneGold,
                  )
                  Surface(
                    color = NeonEmerald.copy(alpha = 0.20f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(0.9.dp, NeonEmerald.copy(alpha = 0.72f)),
                  ) {
                    Text(
                      text = "VERIFIED",
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 8.5.sp,
                        letterSpacing = 0.8.sp,
                      ),
                      color = NeonEmerald,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                  }
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = AppIcons.Timer,
                    contentDescription = null,
                    tint = NeonEmerald,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = stringResource(R.string.vip_remaining_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(
                  text = formatVipCountdown(vipState.remainingSeconds),
                  fontFamily = JetBrainsMonoFamily,
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp,
                  color = NeonEmerald,
                  modifier = Modifier.testTag("vip_countdown_text"),
                )
              }

              LinearProgressIndicator(
                progress = { ratio },
                color = ImperialGoldBright,
                trackColor = RoyalGold.copy(alpha = 0.16f),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(6.dp)
                  .clip(RoundedCornerShape(999.dp)),
              )

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    imageVector = AppIcons.Key,
                    contentDescription = null,
                    tint = RoyalGold,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = vipState.activeKey,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    color = RoyalGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = {
                    copyText(context, "VIP Key", vipState.activeKey)
                    copiedKey = true
                  },
                  modifier = Modifier.size(40.dp),
                ) {
                  Icon(
                    imageVector = if (copiedKey) Icons.Default.Check else AppIcons.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_link),
                    tint = if (copiedKey) NeonEmerald else RoyalGold,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = AppIcons.Shield,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(15.dp),
                  )
                  Text(
                    text = stringResource(R.string.vip_device_shield_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(
                  text = vipState.deviceShieldId.take(12).uppercase(),
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 11.sp,
                  color = ElectricCyan,
                )
              }

              OutlinedButton(
                onClick = {
                  val receipt = buildString {
                    appendLine("ARIYAN GLORY PRO · VIP RECEIPT")
                    appendLine("Status: ACTIVE")
                    appendLine("Key: ${vipState.activeKey}")
                    appendLine("Remaining: ${formatVipCountdown(vipState.remainingSeconds)}")
                    appendLine("Device: ${vipState.deviceName} (${vipState.deviceShieldId.take(12).uppercase()})")
                  }
                  copyText(context, "VIP Pass Receipt", receipt)
                  copiedReceipt = true
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, (if (copiedReceipt) NeonEmerald else RoyalGold).copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(
                  contentColor = if (copiedReceipt) NeonEmerald else RoyalGold,
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(44.dp),
              ) {
                Icon(
                  imageVector = if (copiedReceipt) Icons.Default.Check else AppIcons.ContentCopy,
                  contentDescription = null,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (copiedReceipt) "Pass Receipt Copied" else "Copy VIP Pass Receipt",
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
              }
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          VipExclusivePerksGrid(vipActive = true)
        } else {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.25f)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 12.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = AppIcons.Shield,
                  contentDescription = null,
                  tint = ElectricCyan,
                  modifier = Modifier.size(15.dp),
                )
                Text(
                  text = stringResource(R.string.vip_device_shield_label),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text = vipState.deviceShieldId.take(12).uppercase(),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                color = ElectricCyan,
              )
            }
          }

          Surface(
            color = Color(0xCC0A0D16),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.2.dp, GoldSpecularBorder.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .background(
                  Brush.verticalGradient(
                    colors = listOf(RoyalGold.copy(alpha = 0.08f), Color.Transparent),
                  ),
                )
                .padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              OutlinedTextField(
                value = keyInput,
                onValueChange = {
                  keyInput = it
                  if (localEmptyError != null) localEmptyError = null
                  if (vipErrorMessage != null) onClearError()
                },
                singleLine = true,
                isError = displayError != null,
                label = { Text(stringResource(R.string.vip_key_label)) },
                placeholder = { Text(stringResource(R.string.vip_key_hint)) },
                leadingIcon = {
                  Icon(
                    imageVector = AppIcons.Key,
                    contentDescription = null,
                    tint = if (displayError != null) SignalCrimson else ChampagneGold,
                    modifier = Modifier.size(19.dp),
                  )
                },
                textStyle = TextStyle(
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 13.5.sp,
                  color = MaterialTheme.colorScheme.onSurface,
                ),
                keyboardOptions = KeyboardOptions(
                  keyboardType = KeyboardType.Ascii,
                  imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { verifyAttempt() }),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = ImperialGoldBright,
                  unfocusedBorderColor = RoyalGold.copy(alpha = 0.35f),
                  errorBorderColor = SignalCrimson,
                  focusedLabelColor = ImperialGoldBright,
                  unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  errorLabelColor = SignalCrimson,
                  cursorColor = ChampagneGold,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("vip_key_input"),
              )

              AnimatedVisibility(visible = displayError != null) {
                Surface(
                  color = SignalCrimson.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = AppIcons.ErrorOutline,
                      contentDescription = null,
                      tint = SignalCrimson,
                      modifier = Modifier.size(18.dp),
                    )
                    Text(
                      text = displayError.orEmpty(),
                      style = MaterialTheme.typography.labelMedium,
                      color = SignalCrimson,
                      modifier = Modifier.testTag("vip_error_text"),
                    )
                  }
                }
              }

              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .clip(RoundedCornerShape(999.dp))
                  .background(
                    if (!vipState.isVerifying) {
                      Brush.horizontalGradient(
                        colors = listOf(ChampagneGold, RoyalGold, RoyalAmber),
                      )
                    } else {
                      Brush.horizontalGradient(
                        colors = listOf(RoyalGold.copy(alpha = 0.5f), RoyalAmber.copy(alpha = 0.5f)),
                      )
                    },
                  )
                  .clickable(enabled = !vipState.isVerifying, onClick = verifyAttempt)
                  .testTag("vip_submit_button"),
                contentAlignment = Alignment.Center,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                  modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                  if (vipState.isVerifying) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(17.dp),
                      strokeWidth = 2.dp,
                      color = OnRoyalGold,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = stringResource(R.string.vip_verifying),
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                      color = OnRoyalGold,
                    )
                  } else {
                    Icon(
                      imageVector = AppIcons.VerifiedUser,
                      contentDescription = null,
                      tint = OnRoyalGold,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = stringResource(R.string.vip_submit_button),
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                      color = OnRoyalGold,
                    )
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          VipExclusivePerksGrid(vipActive = false)
        }

        if (channelUrl.isNotBlank() || supportUrl.isNotBlank()) {
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (channelUrl.isNotBlank()) {
              OutlinedButton(
                onClick = { onOpenChannelUrl(channelUrl) },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("vip_channel_button"),
              ) {
                Icon(imageVector = AppIcons.Campaign, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  text = "Official Channel",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  maxLines = 1,
                )
              }
            }
            if (supportUrl.isNotBlank()) {
              OutlinedButton(
                onClick = { onOpenSupportUrl(supportUrl) },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("vip_support_button"),
              ) {
                Icon(imageVector = AppIcons.HeadsetMic, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  text = "Admin Support",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  maxLines = 1,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onSyncStatus,
            enabled = !isSyncing,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("vip_sync_button"),
          ) {
            if (isSyncing) {
              CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                strokeWidth = 2.dp,
                color = ElectricCyan,
              )
            } else {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = stringResource(R.string.vip_sync_button),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
            )
          }

          TextButton(
            onClick = onDismiss,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("vip_close_button"),
          ) {
            Text(
              text = stringResource(R.string.vip_close_button),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
      }
    }
  }
}

@Composable
internal fun VipFreePostBannerCard(
  post: VipFreePostRecord,
  copied: Boolean,
  onCopyContent: () -> Unit,
  onGooClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.3.dp, NeonEmerald.copy(alpha = 0.65f)),
    modifier = modifier
      .fillMaxWidth()
      .testTag("vip_free_post_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              NeonEmerald.copy(alpha = 0.14f),
              ElectricCyan.copy(alpha = 0.06f),
              Color.Transparent,
            ),
          ),
        )
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color = NeonEmerald.copy(alpha = 0.2f),
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.65f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = AppIcons.Campaign,
              contentDescription = null,
              tint = NeonEmerald,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = stringResource(R.string.vip_free_badge),
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
              ),
              color = NeonEmerald,
            )
          }
        }

        if (post.content.isNotBlank()) {
          IconButton(
            onClick = onCopyContent,
            modifier = Modifier
              .size(40.dp)
              .testTag("vip_free_copy_button"),
          ) {
            Icon(
              imageVector = if (copied) Icons.Default.Check else AppIcons.ContentCopy,
              contentDescription = stringResource(R.string.cd_copy_link),
              tint = if (copied) NeonEmerald else RoyalGold,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }

      if (post.title.isNotBlank() && !post.title.equals("vip key free", ignoreCase = true)) {
        Text(
          text = post.title,
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          color = ImperialGoldBright,
        )
      }

      if (post.content.isNotBlank()) {
        Text(
          text = post.content,
          fontFamily = JetBrainsMonoFamily,
          fontSize = 12.5.sp,
          lineHeight = 18.sp,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      if (post.linkUrl.isNotBlank()) {
        Button(
          onClick = onGooClick,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = NeonEmerald,
            contentColor = Color(0xFF041410),
          ),
          contentPadding = PaddingValues(vertical = 10.dp, horizontal = 16.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("vip_free_goo_button"),
        ) {
          Icon(
            imageVector = AppIcons.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(17.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.vip_free_goo_button),
            style = MaterialTheme.typography.titleSmall.copy(
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.8.sp,
            ),
          )
        }
      }
    }
  }
}

internal fun formatVipCountdown(totalSeconds: Long): String {
  val clamped = totalSeconds.coerceAtLeast(0L)
  val days = clamped / 86_400L
  val hours = (clamped % 86_400L) / 3600L
  val minutes = (clamped % 3600L) / 60L
  val seconds = clamped % 60L
  return if (days > 0L) {
    "%dd %02d:%02d:%02d".format(days, hours, minutes, seconds)
  } else {
    "%02d:%02d:%02d".format(hours, minutes, seconds)
  }
}

private fun copyText(context: Context, label: String, text: String) {
  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}
