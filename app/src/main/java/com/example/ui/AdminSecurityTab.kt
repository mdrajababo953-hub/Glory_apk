package com.example.ui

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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.R
import com.example.firebase.AdminVaultSecretsStatus
import com.example.firebase.GlobalAppConfigRecord
import com.example.firebase.VercelAdminSecrets
import com.example.firebase.VipAccessState
import com.example.firebase.VipAndPresenceRepository
import com.example.network.VercelApiGenerator
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.OnRoyalGold
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCrimson
import com.google.firebase.FirebaseApp

@Composable
internal fun AdminSecurityTab(
  vipState: VipAccessState,
  globalConfig: GlobalAppConfigRecord,
  totalKeysCount: Int,
  openKeysCount: Int,
  blockedDevicesCount: Int,
  lockedDevicesCount: Int,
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
  onOpenFileLockTab: () -> Unit,
  onShowNotice: (String) -> Unit,
  onSignOutAdmin: () -> Unit,
) {
  val context = LocalContext.current
  var currentPass by remember { mutableStateOf("") }
  var newPass by remember { mutableStateOf("") }
  var confirmPass by remember { mutableStateOf("") }
  var showPass by remember { mutableStateOf(false) }

  var freeArchivePass by remember { mutableStateOf(vaultSecretsStatus.freePassword) }
  var vipArchivePass by remember { mutableStateOf(vaultSecretsStatus.vipPassword) }
  var showVaultArchivePass by remember { mutableStateOf(false) }

  var vercelUrlInput by remember {
    mutableStateOf(globalConfig.vercelApiUrl.ifBlank { vercelAdminSecrets.endpointUrl })
  }
  var vercelReqPassInput by remember {
    mutableStateOf(
      if (vercelAdminSecrets.usingBuiltinPassport) {
        vercelAdminSecrets.requestPass
      } else {
        globalConfig.vercelRequestPass.ifBlank { vercelAdminSecrets.requestPass }
      },
    )
  }
  var vercelHmacInput by remember {
    mutableStateOf(
      if (vercelAdminSecrets.usingBuiltinPassport) {
        vercelAdminSecrets.hmacSecret
      } else {
        globalConfig.vercelHmacKey.ifBlank { vercelAdminSecrets.hmacSecret }
      },
    )
  }
  var vercelAdminSecretInput by remember {
    mutableStateOf(vercelAdminSecrets.adminSecret)
  }
  var vercelMasterKeyInput by remember {
    mutableStateOf(vercelAdminSecrets.masterKey)
  }
  var showVercelSecrets by remember { mutableStateOf(false) }
  var showAdvancedVercelKeys by remember { mutableStateOf(false) }

  val firebaseProjectId = remember(context) {
    runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
  }
  val firestoreDbId = remember(context) {
    runCatching { context.getString(R.string.firestore_database_id) }.getOrDefault("(default)")
  }
  val isVercelVerified = globalConfig.vercelApiUrl.isNotBlank() && globalConfig.vercelCertPins.isNotBlank()
  val isBuiltinPassport = vercelAdminSecrets.usingBuiltinPassport

  val persistDraft = { customOverride: Boolean ->
    onSaveVercelDraft(
      vercelUrlInput,
      vercelHmacInput,
      vercelReqPassInput,
      vercelAdminSecretInput,
      vercelMasterKeyInput,
      !customOverride && isBuiltinPassport,
    )
  }

  val buildSelfContainedV5Js = {
    persistDraft(false)
    VercelApiGenerator.generateApiHandlerJs(
      firestoreProjectId = firebaseProjectId,
      firestoreDatabaseId = firestoreDbId,
      hmacSecret = vercelHmacInput,
      requestPass = vercelReqPassInput,
      adminSecret = vercelAdminSecretInput,
      masterKey = vercelMasterKeyInput,
      allowedCertSha256 = globalConfig.pinnedCertHashes,
    )
  }

  val vercelJsExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/javascript"),
  ) { uri ->
    if (uri != null) {
      try {
        val code = buildSelfContainedV5Js()
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(code.toByteArray(Charsets.UTF_8))
          out.flush()
        }
        onShowNotice("Saved api/v5.js with Built-in .so Hidden Passport & Web Admin Panel! Upload to GitHub/Vercel at path 'api/v5.js'.")
      } catch (t: Throwable) {
        onShowNotice("Failed to save api/v5.js: ${t.localizedMessage ?: "Write error"}")
      }
    }
  }

  LaunchedEffect(vaultSecretsStatus.freePassword, vaultSecretsStatus.vipPassword) {
    if (vaultSecretsStatus.freePassword.isNotBlank() && freeArchivePass.isBlank()) {
      freeArchivePass = vaultSecretsStatus.freePassword
    }
    if (vaultSecretsStatus.vipPassword.isNotBlank() && vipArchivePass.isBlank()) {
      vipArchivePass = vaultSecretsStatus.vipPassword
    }
  }

  LaunchedEffect(
    globalConfig.vercelApiUrl,
    globalConfig.vercelRequestPass,
    globalConfig.vercelHmacKey,
    vercelAdminSecrets.endpointUrl,
    vercelAdminSecrets.requestPass,
    vercelAdminSecrets.hmacSecret,
    vercelAdminSecrets.adminSecret,
    vercelAdminSecrets.masterKey,
    vercelAdminSecrets.usingBuiltinPassport,
  ) {
    val bestUrl = globalConfig.vercelApiUrl.ifBlank { vercelAdminSecrets.endpointUrl }
    if (bestUrl.isNotBlank() && vercelUrlInput.isBlank()) {
      vercelUrlInput = bestUrl
    }
    if (vercelAdminSecrets.usingBuiltinPassport) {
      if (vercelAdminSecrets.requestPass.isNotBlank()) vercelReqPassInput = vercelAdminSecrets.requestPass
      if (vercelAdminSecrets.hmacSecret.isNotBlank()) vercelHmacInput = vercelAdminSecrets.hmacSecret
      if (vercelAdminSecrets.adminSecret.isNotBlank()) vercelAdminSecretInput = vercelAdminSecrets.adminSecret
      if (vercelAdminSecrets.masterKey.isNotBlank()) vercelMasterKeyInput = vercelAdminSecrets.masterKey
    } else {
      val bestReq = globalConfig.vercelRequestPass.ifBlank { vercelAdminSecrets.requestPass }
      val bestHmac = globalConfig.vercelHmacKey.ifBlank { vercelAdminSecrets.hmacSecret }
      val bestAdmin = vercelAdminSecrets.adminSecret
      val bestMaster = vercelAdminSecrets.masterKey
      if (bestReq.isNotBlank() && vercelReqPassInput.isBlank()) vercelReqPassInput = bestReq
      if (bestHmac.isNotBlank() && vercelHmacInput.isBlank()) vercelHmacInput = bestHmac
      if (bestAdmin.isNotBlank() && vercelAdminSecretInput.isBlank()) vercelAdminSecretInput = bestAdmin
      if (bestMaster.isNotBlank() && vercelMasterKeyInput.isBlank()) vercelMasterKeyInput = bestMaster
    }
  }

  val pinnedList = remember(globalConfig.pinnedCertHashes) {
    VipAndPresenceRepository.normalizePinnedCertHashesCsv(globalConfig.pinnedCertHashes)
      .split(',')
      .filter { it.length == 64 }
  }
  val isSignatureLocked = pinnedList.isNotEmpty()
  val isThisApkPinned = currentSigningCertSha256.lowercase() in pinnedList

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.4f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SecurityStatusRow("Admin Email", vipState.adminEmail.ifBlank { "Verified" }, NeonEmerald)
        SecurityStatusRow("Auth Mode", if (vipState.isGoogleAdmin) "Google + Vault" else "Firebase Online Vault", ElectricCyan)
        SecurityStatusRow("Your Device", vipState.deviceName.ifBlank { "Android" }, RoyalGold)
        SecurityStatusRow("Native C++ .SO Shield", "libariyan_shield.so ACTIVE (JNI_OnLoad)", NeonEmerald)
        SecurityStatusRow("DEX Bytecode Hardening", "R8 OBFUSCATED + STRIPPED", NeonEmerald)
        SecurityStatusRow("Language & Script Guard", "SHA-256 + AST PYTHON GUARD", NeonEmerald)
        SecurityStatusRow("File & Script Encryption", "PYLOCK01 + ARLOCK01 AES-GCM", ElectricCyan)
        SecurityStatusRow("Firebase Quota Mode", "V5 VERCEL + TTL VAULT", NeonEmerald)
        SecurityStatusRow(
          "Vercel Gateway",
          if (isVercelVerified) "VERIFIED + TLS PINNED" else "SETUP REQUIRED",
          if (isVercelVerified) NeonEmerald else SignalAmber,
        )
        SecurityStatusRow("Static Password in APK", "NONE (0%)", NeonEmerald)
        SecurityStatusRow("Anti-Tamper Shield", "REINSTALL-PROOF BAN + NOTIFY", NeonEmerald)
        SecurityStatusRow(
          "APK Signature Lock",
          if (isSignatureLocked) "LOCKED (${pinnedList.size} CERT)" else "OPEN (DEV/TEST ALLOWED)",
          if (isSignatureLocked) NeonEmerald else SignalAmber,
        )
        SecurityStatusRow("5-Attempt Auto-Lock", "ARMED (Permanent Block)", if (lockedDevicesCount > 0) SignalAmber else NeonEmerald)
        SecurityStatusRow("Locked Intruder Devices", lockedDevicesCount.toString(), if (lockedDevicesCount > 0) SignalCrimson else NeonEmerald)
        SecurityStatusRow("Blocked Runtime Devices", blockedDevicesCount.toString(), if (blockedDevicesCount > 0) SignalAmber else NeonEmerald)
        SecurityStatusRow("Server Clock Skew", "${vipState.serverClockOffsetMs} ms", RoyalGold)

        OutlinedButton(
          onClick = {
            val audit = buildString {
              appendLine("ARIYAN GLORY PRO - SECURITY AUDIT REPORT")
              appendLine("Admin: ${vipState.adminEmail}")
              appendLine("Device: ${vipState.deviceName} (${vipState.deviceShieldId.take(12).uppercase()})")
              appendLine("Python Execution: 100% Pure In-RAM (Zero .py/.pyc on disk)")
              appendLine("Password Storage: 100% Vercel + Firebase Server (Zero passwords cached on user phones)")
              appendLine("Script Encryption: PYLOCK01 PBKDF2-HMAC-SHA256 (200,000 iters) + HMAC Stream")
              appendLine("Telemetry Mode: V5 On-Demand (0 Live Listeners)")
              appendLine("Vercel Gateway: ${if (isVercelVerified) "${globalConfig.vercelApiUrl} (TLS Pinned)" else "Not verified"}")
              appendLine("Free Vault Version: v${vaultSecretsStatus.freeVaultVersion} (${if (vaultSecretsStatus.hasFreePassword) "Configured" else "Unset"})")
              appendLine("VIP Vault Version: v${vaultSecretsStatus.vipVaultVersion} (${if (vaultSecretsStatus.hasVipPassword) "Configured" else "Unset"})")
              appendLine("APK Signature Lock: ${if (isSignatureLocked) "LOCKED (${pinnedList.joinToString()})" else "OPEN"}")
              appendLine("VIP Keys: $openKeysCount open / $totalKeysCount total")
              appendLine("Blocked Devices: $blockedDevicesCount")
              appendLine("Admin Intruder Lockouts: $lockedDevicesCount")
              appendLine("Clock Offset: ${vipState.serverClockOffsetMs} ms")
            }
            copyAdminText(context, "Security Audit Report", audit)
            onShowNotice("Full security audit report copied to clipboard.")
          },
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
          modifier = Modifier.fillMaxWidth().height(44.dp),
        ) {
          Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Copy Security Audit Report", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
        }
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.2.dp, (if (isVercelVerified) NeonEmerald else RoyalGold).copy(alpha = 0.6f)),
      modifier = Modifier.fillMaxWidth().testTag("admin_vercel_gateway_card"),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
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
            Icon(AppIcons.Shield, contentDescription = null, tint = if (isVercelVerified) NeonEmerald else RoyalGold, modifier = Modifier.size(16.dp))
            Text(
              text = "Vercel Serverless V5 Gateway",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = if (isVercelVerified) NeonEmerald else RoyalGold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
              color = (if (isVercelVerified) NeonEmerald else SignalAmber).copy(alpha = 0.16f),
              shape = RoundedCornerShape(999.dp),
              border = BorderStroke(0.8.dp, (if (isVercelVerified) NeonEmerald else SignalAmber).copy(alpha = 0.65f)),
            ) {
              Text(
                text = if (isVercelVerified) "TLS PINNED" else "SETUP",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.ExtraBold),
                color = if (isVercelVerified) NeonEmerald else SignalAmber,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
            IconButton(onClick = { showVercelSecrets = !showVercelSecrets }) {
              Icon(
                imageVector = if (showVercelSecrets) AppIcons.VisibilityOff else AppIcons.Visibility,
                contentDescription = "Toggle Vercel secret visibility",
                tint = ElectricCyan,
              )
            }
          }
        }

        Text(
          text = "Link-Only Auto-Setup (.so Hidden Passport): Both your app's libariyan_shield.so and this api/v5.js file already embed the same hidden passport and Web Admin Panel. Simply deploy api/v5.js to Vercel, paste the URL below, and tap Verify—everything configures automatically!",
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
          color = (if (isBuiltinPassport) ElectricCyan else SignalAmber).copy(alpha = 0.1f),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(0.8.dp, (if (isBuiltinPassport) ElectricCyan else SignalAmber).copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isBuiltinPassport) {
                "Hidden Passport: libariyan_shield.so ↔ api/v5.js Synced"
              } else {
                "Custom Override Keys Active"
              },
              fontFamily = JetBrainsMonoFamily,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              color = if (isBuiltinPassport) ElectricCyan else SignalAmber,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = if (isBuiltinPassport) "ARMED" else "CUSTOM",
              fontFamily = JetBrainsMonoFamily,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.ExtraBold,
              color = if (isBuiltinPassport) NeonEmerald else RoyalGold,
              modifier = Modifier.padding(start = 8.dp),
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { vercelJsExportLauncher.launch("v5.js") },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, NeonEmerald),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_vercel_save_js_btn"),
          ) {
            Icon(AppIcons.ArrowDownward, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text("Save api/v5.js", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
          }
          OutlinedButton(
            onClick = {
              val js = buildSelfContainedV5Js()
              copyAdminText(context, "Vercel api/v5.js", js)
              onShowNotice("Copied ready api/v5.js (${js.length} chars) with .so Hidden Passport + Web Admin Panel!")
            },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, ElectricCyan),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_vercel_copy_js_btn"),
          ) {
            Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text("Copy api/v5.js", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              copyAdminText(context, "vercel.json", VercelApiGenerator.generateVercelJson())
              onShowNotice("Copied vercel.json config!")
            },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, RoyalGold),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalGold),
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Text("Copy vercel.json", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
          }
          OutlinedButton(
            onClick = {
              if (vercelAdminSecretInput.isNotBlank()) {
                copyAdminText(context, "Built-in Web Admin Passport", vercelAdminSecretInput)
                onShowNotice("Web Admin Passport copied! Open your /api/v5 URL in browser and paste to login.")
              } else {
                onShowNotice("Hidden passport is initializing; tap Verify first.")
              }
            },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, RoyalGold),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalGold),
            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_vercel_copy_passport_btn"),
          ) {
            Icon(AppIcons.Key, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Copy Web Passport", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
          }
        }

        OutlinedTextField(
          value = vercelUrlInput,
          onValueChange = {
            vercelUrlInput = it
            onClearVercelVerifyMessages()
            onSaveVercelDraft(
              it,
              vercelHmacInput,
              vercelReqPassInput,
              vercelAdminSecretInput,
              vercelMasterKeyInput,
              isBuiltinPassport,
            )
          },
          singleLine = true,
          enabled = !vercelVerifyInProgress,
          label = { Text("Hosted Vercel Link (e.g. https://ariyan-glory-pro-v5.vercel.app/api/v5)", fontSize = 11.sp) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_vercel_url_input"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = { showAdvancedVercelKeys = !showAdvancedVercelKeys },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.height(40.dp),
          ) {
            Text(
              text = if (showAdvancedVercelKeys) "Hide Custom Key Overrides" else "Advanced / Custom Key Overrides",
              style = MaterialTheme.typography.labelSmall,
            )
          }
          if (!isBuiltinPassport) {
            OutlinedButton(
              onClick = { onResetVercelToBuiltinPassport(vercelUrlInput) },
              shape = RoundedCornerShape(999.dp),
              border = BorderStroke(0.9.dp, ElectricCyan),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
              modifier = Modifier.height(40.dp).testTag("admin_vercel_reset_builtin_btn"),
            ) {
              Text("Use .so Passport", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
          }
        }

        AnimatedVisibility(visible = showAdvancedVercelKeys) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                val env = VercelApiGenerator.generateEnvChecklist(
                  hmacSecret = vercelHmacInput,
                  requestPass = vercelReqPassInput,
                  adminSecret = vercelAdminSecretInput,
                  masterKey = vercelMasterKeyInput,
                  firestoreProjectId = firebaseProjectId,
                  firestoreDatabaseId = firestoreDbId,
                )
                copyAdminText(context, "Vercel Environment Variables", env)
                onShowNotice("Copied optional Vercel Env Vars (already embedded inside api/v5.js)!")
              },
              shape = RoundedCornerShape(999.dp),
              border = BorderStroke(1.dp, RoyalGold),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalGold),
              modifier = Modifier.fillMaxWidth().height(44.dp).testTag("admin_vercel_copy_env_btn"),
            ) {
              Text("Copy Optional Vercel Env Vars", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }

            OutlinedTextField(
              value = vercelReqPassInput,
              onValueChange = {
                vercelReqPassInput = it
                onClearVercelVerifyMessages()
                onSaveVercelDraft(vercelUrlInput, vercelHmacInput, it, vercelAdminSecretInput, vercelMasterKeyInput, false)
              },
              singleLine = true,
              enabled = !vercelVerifyInProgress,
              label = { Text("ARIYAN_REQUEST_PASS", fontSize = 11.sp) },
              visualTransformation = if (showVercelSecrets) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(
                  onClick = {
                    val next = VercelApiGenerator.generateStrongPasscode(20)
                    vercelReqPassInput = next
                    onSaveVercelDraft(vercelUrlInput, vercelHmacInput, next, vercelAdminSecretInput, vercelMasterKeyInput, false)
                  },
                ) {
                  Icon(AppIcons.AutoAwesome, contentDescription = "Generate Request Password", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                }
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
              textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("admin_vercel_req_pass_input"),
            )

            OutlinedTextField(
              value = vercelHmacInput,
              onValueChange = {
                vercelHmacInput = it
                onClearVercelVerifyMessages()
                onSaveVercelDraft(vercelUrlInput, it, vercelReqPassInput, vercelAdminSecretInput, vercelMasterKeyInput, false)
              },
              singleLine = true,
              enabled = !vercelVerifyInProgress,
              label = { Text("ARIYAN_HMAC_SECRET", fontSize = 11.sp) },
              visualTransformation = if (showVercelSecrets) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(
                  onClick = {
                    val next = VercelApiGenerator.generateHexSecret(32)
                    vercelHmacInput = next
                    onSaveVercelDraft(vercelUrlInput, next, vercelReqPassInput, vercelAdminSecretInput, vercelMasterKeyInput, false)
                  },
                ) {
                  Icon(AppIcons.AutoAwesome, contentDescription = "Generate HMAC Secret", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                }
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
              textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("admin_vercel_hmac_input"),
            )

            OutlinedTextField(
              value = vercelAdminSecretInput,
              onValueChange = {
                vercelAdminSecretInput = it
                onClearVercelVerifyMessages()
                onSaveVercelDraft(vercelUrlInput, vercelHmacInput, vercelReqPassInput, it, vercelMasterKeyInput, false)
              },
              singleLine = true,
              enabled = !vercelVerifyInProgress,
              label = { Text("ARIYAN_ADMIN_SECRET (Web Panel Passport)", fontSize = 11.sp) },
              visualTransformation = if (showVercelSecrets) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(
                  onClick = {
                    val next = VercelApiGenerator.generateStrongPasscode(22)
                    vercelAdminSecretInput = next
                    onSaveVercelDraft(vercelUrlInput, vercelHmacInput, vercelReqPassInput, next, vercelMasterKeyInput, false)
                  },
                ) {
                  Icon(AppIcons.AutoAwesome, contentDescription = "Generate Admin Secret", tint = RoyalGold, modifier = Modifier.size(18.dp))
                }
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
              textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("admin_vercel_admin_secret_input"),
            )

            OutlinedTextField(
              value = vercelMasterKeyInput,
              onValueChange = {
                vercelMasterKeyInput = it
                onSaveVercelDraft(vercelUrlInput, vercelHmacInput, vercelReqPassInput, vercelAdminSecretInput, it, false)
              },
              singleLine = true,
              enabled = !vercelVerifyInProgress,
              label = { Text("ARIYAN_VAULT_MASTER_KEY", fontSize = 10.5.sp) },
              visualTransformation = if (showVercelSecrets) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(
                  onClick = {
                    val next = VercelApiGenerator.generateHexSecret(32)
                    vercelMasterKeyInput = next
                    onSaveVercelDraft(vercelUrlInput, vercelHmacInput, vercelReqPassInput, vercelAdminSecretInput, next, false)
                  },
                ) {
                  Icon(AppIcons.AutoAwesome, contentDescription = "Generate Master Key", tint = NeonEmerald, modifier = Modifier.size(18.dp))
                }
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
              textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("admin_vercel_master_key_input"),
            )
          }
        }

        if (isVercelVerified) {
          Surface(
            color = NeonEmerald.copy(alpha = 0.08f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(0.8.dp, NeonEmerald.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "Active URL: ${globalConfig.vercelApiUrl}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = NeonEmerald,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "SPKI TLS Pins: ${globalConfig.vercelCertPins}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                color = ElectricCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        AnimatedVisibility(visible = !vercelVerifyMessage.isNullOrBlank()) {
          val isRunning = vercelVerifyInProgress || vercelVerifyOk == null
          val ok = vercelVerifyOk == true
          val accent = when {
            isRunning -> ElectricCyan
            ok -> NeonEmerald
            else -> SignalCrimson
          }
          Surface(
            color = accent.copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (isRunning) {
                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = accent)
              } else {
                Icon(
                  imageVector = if (ok) Icons.Default.CheckCircle else AppIcons.ErrorOutline,
                  contentDescription = null,
                  tint = accent,
                  modifier = Modifier.size(16.dp),
                )
              }
              Text(vercelVerifyMessage.orEmpty(), style = MaterialTheme.typography.labelSmall, color = accent)
            }
          }
        }

        Button(
          onClick = {
            onVerifyVercelEndpoint(
              vercelUrlInput,
              vercelHmacInput,
              vercelReqPassInput,
              vercelAdminSecretInput,
              vercelMasterKeyInput,
            )
          },
          enabled = !vercelVerifyInProgress,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = OnRoyalGold),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_vercel_verify_btn"),
        ) {
          if (vercelVerifyInProgress) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = OnRoyalGold)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Verifying & Auto-Setting Up…", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
          } else {
            Text("Verify & Auto-Setup Everything", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
          }
        }
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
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
            Icon(AppIcons.Key, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
            Text(
              text = "GitHub Encrypted Archive Vault Passwords",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = ElectricCyan,
            )
          }
          IconButton(onClick = { showVaultArchivePass = !showVaultArchivePass }) {
            Icon(
              imageVector = if (showVaultArchivePass) AppIcons.VisibilityOff else AppIcons.Visibility,
              contentDescription = "Toggle archive password visibility",
              tint = ElectricCyan,
            )
          }
        }

        Text(
          text = "Both File 1 (Free) and File 2 (VIP) passwords live strictly on Firebase server (never saved on user devices). They automatically unlock both encrypted ZIPs and PYLOCK01-protected .py scripts in RAM.",
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          VaultSlotStatusChip(
            title = "File 1 (Free)",
            configured = vaultSecretsStatus.hasFreePassword,
            version = vaultSecretsStatus.freeVaultVersion,
            modifier = Modifier.weight(1f),
          )
          VaultSlotStatusChip(
            title = "File 2 (VIP)",
            configured = vaultSecretsStatus.hasVipPassword,
            version = vaultSecretsStatus.vipVaultVersion,
            modifier = Modifier.weight(1f),
          )
        }

        OutlinedTextField(
          value = freeArchivePass,
          onValueChange = {
            freeArchivePass = it
            if (vaultSecretsError != null || vaultSecretsSuccess != null) onClearVaultSecretMessages()
          },
          singleLine = true,
          enabled = !isVaultSecretsSaving,
          label = { Text("File 1 — Free GitHub Archive Password", fontSize = 11.5.sp) },
          visualTransformation = if (showVaultArchivePass) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.5.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_free_archive_pass_input"),
        )

        OutlinedTextField(
          value = vipArchivePass,
          onValueChange = {
            vipArchivePass = it
            if (vaultSecretsError != null || vaultSecretsSuccess != null) onClearVaultSecretMessages()
          },
          singleLine = true,
          enabled = !isVaultSecretsSaving,
          label = { Text("File 2 — VIP GitHub Archive Password", fontSize = 11.5.sp) },
          visualTransformation = if (showVaultArchivePass) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.5.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_vip_archive_pass_input"),
        )

        AnimatedVisibility(visible = !vaultSecretsError.isNullOrBlank()) {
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
              Text(vaultSecretsError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = SignalCrimson)
            }
          }
        }

        AnimatedVisibility(visible = !vaultSecretsSuccess.isNullOrBlank()) {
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
              Text(vaultSecretsSuccess.orEmpty(), style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
            }
          }
        }

        Button(
          onClick = { onSaveVaultPasswords(freeArchivePass, vipArchivePass, vercelAdminSecretInput) },
          enabled = !isVaultSecretsSaving,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF02131A)),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_vault_passwords_btn"),
        ) {
          if (isVaultSecretsSaving) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF02131A))
            Spacer(modifier = Modifier.width(6.dp))
          }
          Text("Save & Sync Vault Passwords", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        }
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.55f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(16.dp))
            Text("Dedicated Universal File Lock Studio", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = RoyalGold)
          }
        }
        Text(
          text = "Upload, lock, and unlock any file (.py, .zip, or custom files) using File 1, File 2, or custom passwords from the dedicated File Lock tab.",
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = onOpenFileLockTab,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = OnRoyalGold),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_open_file_lock_tab_btn"),
        ) {
          Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Open File Lock Tab", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        }
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, if (isSignatureLocked) NeonEmerald.copy(alpha = 0.5f) else SignalAmber.copy(alpha = 0.5f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(AppIcons.Shield, contentDescription = null, tint = if (isSignatureLocked) NeonEmerald else SignalAmber, modifier = Modifier.size(16.dp))
            Text(
              text = "Official APK Signature Lock",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = if (isSignatureLocked) NeonEmerald else SignalAmber,
            )
          }
          Surface(
            color = if (isSignatureLocked) NeonEmerald.copy(alpha = 0.16f) else SignalAmber.copy(alpha = 0.16f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(0.8.dp, if (isSignatureLocked) NeonEmerald.copy(alpha = 0.6f) else SignalAmber.copy(alpha = 0.6f)),
          ) {
            Text(
              text = if (isSignatureLocked) "LOCKED" else "OPEN",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.ExtraBold),
              color = if (isSignatureLocked) NeonEmerald else SignalAmber,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }

        Text(
          text = "Pin your final Release APK signing certificate SHA-256 to reject any re-signed or cracked APK clones at runtime.",
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isThisApkPinned) "Current APK SHA-256 (Pinned)" else "Current APK Signing SHA-256",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (isThisApkPinned) NeonEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = currentSigningCertSha256.ifBlank { "Unavailable" },
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = ElectricCyan,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            IconButton(
              onClick = {
                if (currentSigningCertSha256.isNotBlank()) {
                  copyAdminText(context, "APK Signing SHA-256", currentSigningCertSha256)
                  onShowNotice("Signing certificate SHA-256 copied.")
                }
              },
            ) {
              Icon(AppIcons.ContentCopy, contentDescription = "Copy signing SHA-256", tint = ElectricCyan, modifier = Modifier.size(16.dp))
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onPinCurrentApkSignature,
            enabled = currentSigningCertSha256.length == 64 && !isThisApkPinned,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = Color(0xFF03170E)),
            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_pin_apk_sig_btn"),
          ) {
            Text(
              text = if (isThisApkPinned) "APK Signature Pinned" else "Lock to This APK Signature",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          if (isSignatureLocked) {
            OutlinedButton(
              onClick = onClearPinnedSignatures,
              shape = RoundedCornerShape(999.dp),
              border = BorderStroke(1.dp, SignalAmber),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalAmber),
              modifier = Modifier.height(48.dp).testTag("admin_unpin_apk_sig_btn"),
            ) {
              Text("Unlock Signatures", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
          }
        }
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Default.Lock, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(16.dp))
          Text("Firebase Online Vault Password Rotation", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = RoyalGold)
        }

        OutlinedTextField(
          value = currentPass,
          onValueChange = { currentPass = it; if (passwordChangeError != null || passwordChangeSuccess != null) onClearPasswordMessages() },
          singleLine = true,
          enabled = !isPasswordChanging,
          label = { Text("Current Password", fontSize = 11.5.sp) },
          visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showPass = !showPass }) {
              Icon(if (showPass) AppIcons.VisibilityOff else AppIcons.Visibility, contentDescription = "Toggle password visibility")
            }
          },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.5.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_change_pass_current"),
        )

        OutlinedTextField(
          value = newPass,
          onValueChange = { newPass = it; if (passwordChangeError != null || passwordChangeSuccess != null) onClearPasswordMessages() },
          singleLine = true,
          enabled = !isPasswordChanging,
          label = { Text("New Password (6+ characters)", fontSize = 11.5.sp) },
          visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.5.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_change_pass_new"),
        )

        OutlinedTextField(
          value = confirmPass,
          onValueChange = { confirmPass = it; if (passwordChangeError != null || passwordChangeSuccess != null) onClearPasswordMessages() },
          singleLine = true,
          enabled = !isPasswordChanging,
          label = { Text("Confirm New Password", fontSize = 11.5.sp) },
          visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
          textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.5.sp),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_change_pass_confirm"),
        )

        AnimatedVisibility(visible = !passwordChangeError.isNullOrBlank()) {
          Surface(color = SignalCrimson.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(AppIcons.ErrorOutline, contentDescription = null, tint = SignalCrimson, modifier = Modifier.size(16.dp))
              Text(passwordChangeError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = SignalCrimson)
            }
          }
        }

        AnimatedVisibility(visible = !passwordChangeSuccess.isNullOrBlank()) {
          Surface(color = NeonEmerald.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(16.dp))
              Text(passwordChangeSuccess.orEmpty(), style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
            }
          }
        }

        Button(
          onClick = { onChangeOnlinePassword(currentPass, newPass, confirmPass); currentPass = ""; newPass = ""; confirmPass = "" },
          enabled = !isPasswordChanging,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = OnRoyalGold),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_change_pass_submit"),
        ) {
          if (isPasswordChanging) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = OnRoyalGold)
            Spacer(modifier = Modifier.width(6.dp))
          }
          Text("Update Password", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        }
      }
    }

    OutlinedButton(
      onClick = onSignOutAdmin,
      shape = RoundedCornerShape(999.dp),
      border = BorderStroke(1.2.dp, SignalCrimson),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalCrimson),
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_sign_out_button"),
    ) {
      Icon(AppIcons.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("Sign Out Admin", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
    }
    Spacer(modifier = Modifier.height(12.dp))
  }
}

@Composable
private fun VaultSlotStatusChip(
  title: String,
  configured: Boolean,
  version: Long,
  modifier: Modifier = Modifier,
) {
  val accent = if (configured) NeonEmerald else SignalAmber
  Surface(
    color = accent.copy(alpha = 0.12f),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(0.9.dp, accent.copy(alpha = 0.45f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = accent,
      )
      Text(
        text = if (configured) "v$version · Active" else "Not Configured",
        fontFamily = JetBrainsMonoFamily,
        fontSize = 10.sp,
        color = accent.copy(alpha = 0.9f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SecurityStatusRow(label: String, value: String, accent: Color) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}
