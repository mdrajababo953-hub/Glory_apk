package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.firebase.AdminLockoutStatus
import com.example.ui.theme.CyberViolet
import com.example.ui.theme.DeepGoldSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ImperialGoldBright
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalAmber
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCrimson

@Composable
internal fun AdminLoginDialog(
  isAuthInProgress: Boolean,
  loginError: String?,
  lockoutStatus: AdminLockoutStatus,
  maxAttempts: Int = 5,
  rgbSweepBrush: Brush,
  rgbAngle: Float,
  onClearError: () -> Unit,
  onSubmitOnlineLogin: (email: String, password: String) -> Unit,
  onGoogleLoginClick: () -> Unit,
  onBrowserLoginClick: () -> Unit,
  onDismiss: () -> Unit,
) {
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }
  val isPermanentlyLocked = lockoutStatus.locked

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(
        1.8.dp,
        if (isPermanentlyLocked) Brush.linearGradient(listOf(SignalCrimson, SignalCrimson)) else rgbSweepBrush,
      ),
      tonalElevation = 14.dp,
      shadowElevation = 24.dp,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 16.dp)
        .widthIn(max = 440.dp)
        .heightIn(max = 690.dp)
        .testTag("admin_login_dialog"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .background(
            Brush.verticalGradient(
              colors = if (isPermanentlyLocked) {
                listOf(
                  SignalCrimson.copy(alpha = 0.2f),
                  DeepGoldSurface.copy(alpha = 0.2f),
                  Color.Transparent,
                )
              } else {
                listOf(
                  CyberViolet.copy(alpha = 0.16f),
                  DeepGoldSurface.copy(alpha = 0.36f),
                  Color.Transparent,
                )
              },
            ),
          )
          .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(
              if (isPermanentlyLocked) SignalCrimson.copy(alpha = 0.16f) else DeepGoldSurface.copy(alpha = 0.92f),
              CircleShape,
            )
            .drawBehind {
              val radius = (size.minDimension / 2f) - 2.dp.toPx()
              if (isPermanentlyLocked) {
                drawCircle(
                  color = SignalCrimson,
                  radius = radius,
                  style = Stroke(width = 2.4.dp.toPx()),
                )
              } else {
                rotate(degrees = rgbAngle, pivot = center) {
                  drawCircle(
                    brush = rgbSweepBrush,
                    radius = radius,
                    style = Stroke(width = 2.4.dp.toPx()),
                  )
                }
              }
            },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (isPermanentlyLocked) AppIcons.GppBad else AppIcons.AdminPanelSettings,
            contentDescription = stringResource(R.string.cd_admin_login),
            tint = if (isPermanentlyLocked) SignalCrimson else RoyalGold,
            modifier = Modifier.size(32.dp),
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (isPermanentlyLocked) {
          Surface(
            color = SignalCrimson.copy(alpha = 0.18f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.7f)),
          ) {
            Text(
              text = "SECURITY SHIELD · LOCKED",
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
              ),
              color = SignalCrimson,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          Text(
            text = "ADMIN PANEL PERMANENTLY BLOCKED",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = SignalCrimson,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("admin_login_locked_title"),
          )

          Spacer(modifier = Modifier.height(8.dp))

          Surface(
            color = SignalCrimson.copy(alpha = 0.12f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "Blocked after $maxAttempts failed Admin login attempts (${lockoutStatus.failedAttempts}/$maxAttempts). Contact an authorized administrator to unlock this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
              )
              if (lockoutStatus.reason.isNotBlank()) {
                Text(
                  text = lockoutStatus.reason,
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 10.sp,
                  color = SignalCrimson,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        } else {
          Surface(
            color = RoyalAmber.copy(alpha = 0.16f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.55f)),
          ) {
            Text(
              text = stringResource(R.string.admin_login_badge),
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
              ),
              color = RoyalGold,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
          }

          Spacer(modifier = Modifier.height(8.dp))

          Text(
            text = stringResource(R.string.admin_login_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = ImperialGoldBright,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(4.dp))

          Text(
            text = stringResource(R.string.admin_login_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )

          AnimatedVisibility(visible = lockoutStatus.failedAttempts > 0) {
            val remaining = (maxAttempts - lockoutStatus.failedAttempts).coerceAtLeast(1)
            Surface(
              color = SignalAmber.copy(alpha = 0.16f),
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.55f)),
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = AppIcons.WarningAmber,
                  contentDescription = null,
                  tint = SignalAmber,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "Security Warning: Attempt ${lockoutStatus.failedAttempts}/$maxAttempts ($remaining remaining before permanent block)",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = SignalAmber,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          OutlinedTextField(
            value = email,
            onValueChange = {
              email = it
              if (loginError != null) onClearError()
            },
            singleLine = true,
            enabled = !isAuthInProgress,
            label = { Text(stringResource(R.string.admin_login_email_label)) },
            placeholder = { Text(stringResource(R.string.admin_login_email_hint)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Default.Email,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(18.dp),
              )
            },
            textStyle = TextStyle(
              fontFamily = JetBrainsMonoFamily,
              fontSize = 13.sp,
              color = MaterialTheme.colorScheme.onSurface,
            ),
            keyboardOptions = KeyboardOptions(
              keyboardType = KeyboardType.Email,
              imeAction = ImeAction.Next,
            ),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = RoyalGold,
              unfocusedBorderColor = MaterialTheme.colorScheme.outline,
              focusedLabelColor = RoyalGold,
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("admin_login_email_input"),
          )

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedTextField(
            value = password,
            onValueChange = {
              password = it
              if (loginError != null) onClearError()
            },
            singleLine = true,
            enabled = !isAuthInProgress,
            isError = loginError != null,
            label = { Text(stringResource(R.string.admin_login_password_label)) },
            placeholder = { Text(stringResource(R.string.admin_login_password_hint)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = if (loginError != null) SignalCrimson else RoyalGold,
                modifier = Modifier.size(18.dp),
              )
            },
            trailingIcon = {
              IconButton(onClick = { passwordVisible = !passwordVisible }) {
                Icon(
                  imageVector = if (passwordVisible) AppIcons.VisibilityOff else AppIcons.Visibility,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            textStyle = TextStyle(
              fontFamily = JetBrainsMonoFamily,
              fontSize = 13.sp,
              color = MaterialTheme.colorScheme.onSurface,
            ),
            keyboardOptions = KeyboardOptions(
              keyboardType = KeyboardType.Password,
              imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmitOnlineLogin(email, password) }),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = RoyalGold,
              unfocusedBorderColor = MaterialTheme.colorScheme.outline,
              errorBorderColor = SignalCrimson,
              focusedLabelColor = RoyalGold,
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("admin_login_password_input"),
          )

          AnimatedVisibility(visible = loginError != null) {
            Surface(
              color = SignalCrimson.copy(alpha = 0.14f),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.5f)),
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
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
                  text = loginError.orEmpty(),
                  style = MaterialTheme.typography.labelMedium,
                  color = SignalCrimson,
                  modifier = Modifier.testTag("admin_login_error"),
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          Button(
            onClick = { onSubmitOnlineLogin(email, password) },
            enabled = !isAuthInProgress,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = OnRoyalGold,
              disabledContainerColor = RoyalGold.copy(alpha = 0.45f),
              disabledContentColor = OnRoyalGold.copy(alpha = 0.7f),
            ),
            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("admin_login_submit_button"),
          ) {
            if (isAuthInProgress) {
              CircularProgressIndicator(
                modifier = Modifier.size(17.dp),
                strokeWidth = 2.dp,
                color = OnRoyalGold,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.vip_verifying),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              )
            } else {
              Icon(
                imageVector = AppIcons.Shield,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.admin_login_submit_button),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Text(
              text = stringResource(R.string.admin_login_google_divider),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onGoogleLoginClick,
              enabled = !isAuthInProgress,
              shape = RoundedCornerShape(999.dp),
              border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("admin_google_login_button"),
            ) {
              Icon(
                imageVector = AppIcons.Login,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = stringResource(R.string.admin_login_google_button),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
              )
            }

            OutlinedButton(
              onClick = onBrowserLoginClick,
              enabled = !isAuthInProgress,
              shape = RoundedCornerShape(999.dp),
              border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.55f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalGold),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("admin_browser_login_button"),
            ) {
              Icon(
                imageVector = AppIcons.Public,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = stringResource(R.string.auth_browser_login_button),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        TextButton(
          onClick = onDismiss,
          enabled = !isAuthInProgress,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("admin_login_close_button"),
        ) {
          Text(
            text = stringResource(R.string.vip_close_button),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
