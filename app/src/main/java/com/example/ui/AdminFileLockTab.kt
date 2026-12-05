package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.firebase.AdminVaultSecretsStatus
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCrimson

@Composable
internal fun AdminFileLockTab(
  vaultSecretsStatus: AdminVaultSecretsStatus,
  pyLockState: PyLockToolState,
  onPickFileUri: (Uri) -> Unit,
  onLockSelectedFile: (mode: PyLockPasswordMode, customPassword: String, keepExactName: Boolean) -> Unit,
  onUnlockSelectedFile: (mode: PyLockPasswordMode, customPassword: String) -> Unit,
  onDirectDownload: ((fileName: String, mimeType: String) -> Unit) -> Unit,
  onClearTool: () -> Unit,
  onClearMessages: () -> Unit,
  onOpenSecurityTab: () -> Unit,
  onShowNotice: (String) -> Unit,
) {
  val context = LocalContext.current
  var selectedMode by remember { mutableStateOf(PyLockPasswordMode.APP_EXCLUSIVE) }
  var customPass by remember { mutableStateOf("") }
  var showCustomPass by remember { mutableStateOf(false) }
  var keepExactName by remember { mutableStateOf(false) }

  val filePickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      onPickFileUri(uri)
    }
  }

  val fileExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("*/*"),
  ) { uri ->
    val bytes = if (pyLockState.outputBytes.isNotEmpty()) {
      pyLockState.outputBytes
    } else {
      pyLockState.encryptedCode.toByteArray(Charsets.UTF_8)
    }
    if (uri != null && bytes.isNotEmpty()) {
      try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(bytes)
          out.flush()
        }
        onShowNotice("Saved ${pyLockState.outputFileName.ifBlank { "locked_file" }} successfully!")
      } catch (t: Throwable) {
        onShowNotice("Failed to save file: ${t.localizedMessage ?: "Write error"}")
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.6f)),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("admin_file_lock_card"),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Default.Lock,
              contentDescription = null,
              tint = RoyalGold,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Universal File Locker & Unlocker",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
              color = RoyalGold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Surface(
            color = ElectricCyan.copy(alpha = 0.16f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(0.8.dp, ElectricCyan.copy(alpha = 0.6f)),
          ) {
            Text(
              text = "AES-GCM + PYLOCK",
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
              ),
              color = ElectricCyan,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }

        Text(
          text = "Upload any file (.py, .zip, config, binary up to 10 MB) and cloak it with App-Only (.a9xbd · No Pass) into an unreadable opaque binary bound exclusively to libariyan_shield.so — only ARIYAN GLORY PRO RAM can run it.",
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (pyLockState.sourceFileName.isBlank()) {
          Surface(
            onClick = {
              onClearMessages()
              filePickerLauncher.launch(arrayOf("*/*"))
            },
            shape = RoundedCornerShape(14.dp),
            color = ElectricCyan.copy(alpha = 0.09f),
            border = BorderStroke(1.2.dp, ElectricCyan.copy(alpha = 0.7f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("admin_file_lock_pick_btn"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = AppIcons.OpenInNew,
                contentDescription = "Upload any file",
                tint = ElectricCyan,
                modifier = Modifier.size(24.dp),
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "Upload Any File to Lock or Unlock",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = ElectricCyan,
                )
                Text(
                  text = "Supports .py scripts, .zip archives, configs & any binary (max 10 MB)",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        } else {
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
              1.dp,
              (if (pyLockState.syntaxValid) NeonEmerald else SignalAmber).copy(alpha = 0.6f),
            ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 11.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "${pyLockState.sourceFileName} (${pyLockState.sourceBytes} B)",
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = ElectricCyan,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (pyLockState.detectedLockFormat.isNotBlank()) {
                  Text(
                    text = pyLockState.detectedLockFormat,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.5.sp,
                    color = RoyalGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = pyLockState.syntaxMessage.ifBlank { "Uploaded" },
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 9.5.sp,
                  color = if (pyLockState.syntaxValid) NeonEmerald else SignalCrimson,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              OutlinedButton(
                onClick = {
                  onClearMessages()
                  filePickerLauncher.launch(arrayOf("*/*"))
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                modifier = Modifier
                  .height(40.dp)
                  .testTag("admin_file_lock_pick_btn"),
              ) {
                Text("Replace", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
              }
              IconButton(
                onClick = {
                  onClearTool()
                  onShowNotice("Cleared uploaded file from locker.")
                },
                modifier = Modifier
                  .size(44.dp)
                  .testTag("admin_file_lock_clear_btn"),
              ) {
                Icon(
                  imageVector = AppIcons.DeleteOutline,
                  contentDescription = "Remove uploaded file",
                  tint = SignalCrimson,
                  modifier = Modifier.size(19.dp),
                )
              }
            }
          }
        }

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            listOf(
              Triple(PyLockPasswordMode.APP_EXCLUSIVE, "App-Only (No Pass)", Color(0xFF00E5A3)) to "admin_file_lock_mode_app_only",
              Triple(PyLockPasswordMode.VIP_VAULT, "File 2 (VIP)", RoyalGold) to "admin_file_lock_mode_vip",
            ),
            listOf(
              Triple(PyLockPasswordMode.FREE_VAULT, "File 1 (Free)", ElectricCyan) to "admin_file_lock_mode_free",
              Triple(PyLockPasswordMode.CUSTOM, "Custom Key", NeonEmerald) to "admin_file_lock_mode_custom",
            ),
          ).forEach { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              rowItems.forEach { (item, tag) ->
                val (mode, label, accent) = item
                val selected = selectedMode == mode
                Surface(
                  onClick = {
                    selectedMode = mode
                    onClearMessages()
                  },
                  shape = RoundedCornerShape(999.dp),
                  color = if (selected) accent.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surface,
                  border = BorderStroke(
                    1.dp,
                    if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag(tag),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                  ) {
                    Text(
                      text = label,
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                      ),
                      color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }

        if (selectedMode == PyLockPasswordMode.CUSTOM) {
          OutlinedTextField(
            value = customPass,
            onValueChange = {
              customPass = it
              onClearMessages()
            },
            singleLine = true,
            enabled = !pyLockState.isProcessing,
            label = { Text("Custom Lock/Unlock Password (4+ chars)", fontSize = 11.5.sp) },
            visualTransformation = if (showCustomPass) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(onClick = { showCustomPass = !showCustomPass }) {
                Icon(
                  imageVector = if (showCustomPass) AppIcons.VisibilityOff else AppIcons.Visibility,
                  contentDescription = "Toggle custom file lock password",
                )
              }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.5.sp),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("admin_file_lock_custom_pass_input"),
          )
        } else if (selectedMode == PyLockPasswordMode.APP_EXCLUSIVE) {
          Surface(
            color = Color(0xFF00E5A3).copy(alpha = 0.11f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFF00E5A3).copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = Color(0xFF00E5A3),
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "App-Only Shield (.a9xbd): No password needed! Every file turns into an unreadable opaque .a9xbd binary (zero headers, zero Python signatures) bound strictly to libariyan_shield.so — only this app can unlock and run it directly in RAM.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                color = Color(0xFFA7F3D0),
                modifier = Modifier.weight(1f),
              )
            }
          }
        } else {
          val activeVaultPass = if (selectedMode == PyLockPasswordMode.FREE_VAULT) {
            vaultSecretsStatus.freePassword
          } else {
            vaultSecretsStatus.vipPassword
          }
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(
              0.9.dp,
              (if (activeVaultPass.length >= 4) NeonEmerald else SignalAmber).copy(alpha = 0.5f),
            ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = if (activeVaultPass.length >= 4) {
                  "Synced ${if (selectedMode == PyLockPasswordMode.FREE_VAULT) "File 1 (Free)" else "File 2 (VIP)"} Firebase password ready."
                } else {
                  "Vault password missing — set it in Security tab."
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = if (activeVaultPass.length >= 4) NeonEmerald else SignalAmber,
                modifier = Modifier.weight(1f),
              )
              if (activeVaultPass.length < 4) {
                OutlinedButton(
                  onClick = onOpenSecurityTab,
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(1.dp, ElectricCyan),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                  modifier = Modifier.height(36.dp),
                ) {
                  Text("Set Key", style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        }

        if (!pyLockState.isAlreadyLockedFile) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              onClick = { keepExactName = true },
              shape = RoundedCornerShape(999.dp),
              color = if (keepExactName) ElectricCyan.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
              border = BorderStroke(
                1.dp,
                if (keepExactName) ElectricCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
              ),
              modifier = Modifier
                .weight(1f)
                .height(38.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(
                  text = "Keep Exact Filename",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                  color = if (keepExactName) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Surface(
              onClick = { keepExactName = false },
              shape = RoundedCornerShape(999.dp),
              color = if (!keepExactName) RoyalGold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
              border = BorderStroke(
                1.dp,
                if (!keepExactName) RoyalGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
              ),
              modifier = Modifier
                .weight(1f)
                .height(38.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(
                  text = when {
                    selectedMode == PyLockPasswordMode.APP_EXCLUSIVE -> "Convert to .a9xbd"
                    pyLockState.isPythonFile -> "Prefix protected_"
                    else -> "Add .arlock"
                  },
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                  color = if (!keepExactName) RoyalGold else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        AnimatedVisibility(visible = !pyLockState.error.isNullOrBlank()) {
          Surface(
            color = SignalCrimson.copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(AppIcons.ErrorOutline, contentDescription = null, tint = SignalCrimson, modifier = Modifier.size(16.dp))
              Text(pyLockState.error.orEmpty(), style = MaterialTheme.typography.labelSmall, color = SignalCrimson)
            }
          }
        }

        AnimatedVisibility(visible = !pyLockState.success.isNullOrBlank()) {
          Surface(
            color = NeonEmerald.copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(16.dp))
              Text(pyLockState.success.orEmpty(), style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
            }
          }
        }

        if (pyLockState.isAlreadyLockedFile) {
          Button(
            onClick = { onUnlockSelectedFile(selectedMode, customPass) },
            enabled = !pyLockState.isProcessing,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF02151B)),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("admin_file_unlock_btn"),
          ) {
            if (pyLockState.isProcessing) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF02151B))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Decrypting & Verifying…", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            } else {
              Text("Unlock & Verify Locked File", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
          }
        } else {
          Button(
            onClick = { onLockSelectedFile(selectedMode, customPass, keepExactName) },
            enabled = !pyLockState.isProcessing &&
              (pyLockState.sourceRawBytes.isNotEmpty() || pyLockState.sourceContent.isNotBlank()) &&
              (!pyLockState.isPythonFile || pyLockState.syntaxValid),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = OnRoyalGold),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("admin_file_lock_encrypt_btn"),
          ) {
            if (pyLockState.isProcessing) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = OnRoyalGold)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Encrypting & Locking…", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            } else {
              Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = when {
                  selectedMode == PyLockPasswordMode.APP_EXCLUSIVE ->
                    "Cloak File (.a9xbd · App-Only No Pass)"
                  pyLockState.isPythonFile ->
                    "Lock Script (PYLOCK01)"
                  else ->
                    "Lock File (ARLOCK01 · AES-GCM)"
                },
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              )
            }
          }
        }

        AnimatedVisibility(visible = pyLockState.hasOutput) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  onDirectDownload { fallbackName, _ ->
                    fileExportLauncher.launch(fallbackName)
                  }
                },
                enabled = !pyLockState.isProcessing,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = Color(0xFF03170E)),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("admin_file_lock_download_btn"),
              ) {
                Icon(AppIcons.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Direct Download",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              OutlinedButton(
                onClick = {
                  fileExportLauncher.launch(pyLockState.outputFileName.ifBlank { "locked_file.a9xbd" })
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, RoyalGold),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalGold),
                modifier = Modifier
                  .height(48.dp)
                  .testTag("admin_file_lock_save_btn"),
              ) {
                Text("Save As…", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (pyLockState.encryptedCode.isNotEmpty()) {
                OutlinedButton(
                  onClick = {
                    copyAdminText(context, pyLockState.outputFileName.ifBlank { "Locked Script" }, pyLockState.encryptedCode)
                    onShowNotice("Copied ${pyLockState.outputFileName} (${pyLockState.encryptedCode.length} chars).")
                  },
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(1.dp, ElectricCyan),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                  modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("admin_file_lock_copy_btn"),
                ) {
                  Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                  Spacer(modifier = Modifier.width(5.dp))
                  Text("Copy Text", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
              }
              OutlinedButton(
                onClick = {
                  onClearTool()
                  onShowNotice("Cleared output from File Lock workspace.")
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, SignalCrimson),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalCrimson),
                modifier = Modifier
                  .weight(1f)
                  .height(44.dp)
                  .testTag("admin_file_lock_delete_btn"),
              ) {
                Icon(AppIcons.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Clear", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
              }
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(12.dp))
  }
}
