package com.example.python

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import android.view.ViewGroup
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.firebase.LocalVipVaultStore
import com.example.security.NativeShieldBridge
import com.example.service.PythonRunnerService
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object IntegrityGuard {

  private const val SLOT_TAMPER_LOCK = "t_s5.bin"
  private const val TAMPER_NOTIF_CHANNEL_ID = "ariyan_security_lock_v5"
  private const val TAMPER_NOTIF_ID = 9505
  private const val PREFS_PENDING_TAMPER = "tamper_pending_v5"
  private const val KEY_PENDING_REASON = "pending_reason"
  private const val KEY_PENDING_TS = "pending_ts"
  private const val PREFIX_LOCAL_TAMPER = "LOCKED_LOCAL|"
  private const val PREFIX_SERVER_BAN = "LOCKED_SERVER|"

  private val _permanentLockReason = MutableStateFlow<String?>(null)
  val permanentLockReason: StateFlow<String?> = _permanentLockReason.asStateFlow()

  private val ALLOWED_ACTIVITIES = setOf(
    "com.example.MainActivity",
    "androidx.compose.ui.tooling.PreviewActivity",
    "androidx.activity.ComponentActivity",
    "com.google.firebase.auth.internal.GenericIdpActivity",
    "com.google.firebase.auth.internal.RecaptchaActivity",
    "androidx.credentials.playservices.HiddenActivity",
    "androidx.credentials.playservices.IdentityCredentialApiHiddenActivity",
    "com.google.android.gms.auth.api.signin.internal.SignInHubActivity",
    "com.google.android.gms.common.api.GoogleApiActivity",
    "com.google.android.play.core.common.PlayCoreDialogWrapperActivity",
  )

  private val ALLOWED_SERVICES = setOf(
    "com.example.service.PythonRunnerService",
    "com.google.firebase.components.ComponentDiscoveryService",
    "androidx.credentials.playservices.CredentialProviderMetadataHolder",
    "com.google.android.gms.auth.api.signin.RevocationBoundService",
    "com.google.android.gms.metadata.ModuleDependencies",
  )

  private val ALLOWED_MAIN_METHODS = setOf("onCreate", "onResume")

  // Public AOSP testkey / common re-signing test certificates (lowercase SHA-256 hex)
  private val KNOWN_PUBLIC_TEST_CERTS = setOf(
    "a40da80a59d170caa950cf15c18c454d47a39b26989d8b640ecd745ba71bf5dc", // AOSP testkey
    "61ed377e85d386a8dfee6b864bd85b0bfaa5af81404a3d5a5178bb71b9f8f8f8",
    "38918a453d07199354f8b19af05ec6562ced5788a0f6b4b389d5594c0c40df96",
  )

  private val HOOK_CLASSES = arrayOf(
    "de.robv.android.xposed.XposedBridge",
    "de.robv.android.xposed.XposedHelpers",
    "org.lsposed.lspd.core.Startup",
    "org.lsposed.lspatch.loader.LSPatchLoader",
    "com.bin.mt.apksignaturekiller.HookApplication",
    "cc.binmt.signature.PmsHookApplication",
    "top.niunaijun.blackbox.BlackBoxCore",
    "com.saurik.substrate.MS",
    "com.elderdrivers.riru.edxp.Main",
  )

  private val SUSPICIOUS_MAP_MARKERS = arrayOf(
    "frida-agent",
    "frida-gadget",
    "libfrida",
    "libxposed",
    "liblsposed",
    "libsubstrate",
    "edxposed",
    "zygisk",
    "lspd",
    "lsposed",
    "lspatch",
    "libdobby",
    "signaturekiller",
    "binmt",
  )

  private fun isRobolectricHost(): Boolean {
    return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
  }

  @Suppress("DEPRECATION")
  fun getSigningCertSha256(context: Context): String {
    if (isRobolectricHost()) return "robolectric"
    return try {
      val appCtx = context.applicationContext
      val pm = appCtx.packageManager
      val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val pkgInfo = pm.getPackageInfo(appCtx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val info = pkgInfo.signingInfo ?: return ""
        if (info.hasMultipleSigners()) return ""
        info.apkContentsSigners
      } else {
        val pkgInfo = pm.getPackageInfo(appCtx.packageName, PackageManager.GET_SIGNATURES)
        val sigs = pkgInfo.signatures ?: return ""
        if (sigs.size != 1) return ""
        sigs
      }
      if (certs.isNullOrEmpty()) return ""
      val digest = MessageDigest.getInstance("SHA-256").digest(certs[0].toByteArray())
      digest.joinToString("") { "%02x".format(it) }
    } catch (_: Throwable) {
      ""
    }
  }

  fun verifyPinnedSignature(context: Context, pinnedCsv: String): Boolean {
    val clean = pinnedCsv.trim().lowercase()
    if (clean.isEmpty() || isRobolectricHost()) return true
    val allowed = clean.split(',').map { it.trim() }.filter { it.length == 64 }.toSet()
    if (allowed.isEmpty()) return true
    val actual = getSigningCertSha256(context)
    return actual.length == 64 && actual in allowed
  }

  private fun hasActiveInstrumentationOrHooks(): Boolean {
    if (isRobolectricHost()) return false
    for (clsName in HOOK_CLASSES) {
      try {
        Class.forName(clsName, false, IntegrityGuard::class.java.classLoader)
        return true
      } catch (_: Throwable) {
      }
    }
    try {
      val mapsFile = File("/proc/self/maps")
      if (mapsFile.isFile) {
        val content = mapsFile.readText(Charsets.UTF_8).lowercase()
        for (marker in SUSPICIOUS_MAP_MARKERS) {
          if (content.contains(marker)) return true
        }
      }
    } catch (_: Throwable) {
    }
    if (!BuildConfig.DEBUG) {
      try {
        val status = File("/proc/self/status")
        if (status.isFile) {
          val line = status.useLines { lines ->
            lines.firstOrNull { it.startsWith("TracerPid:") }
          }
          val tracer = line?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
          if (tracer > 0) return true
        }
      } catch (_: Throwable) {
      }
    }
    return false
  }

  private fun tamperAad(appCtx: Context): String = "${appCtx.packageName}|TAMPER_LOCK_V5"

  @Volatile
  private var crackNotifSentInProcess = false

  private fun readTamperMarker(context: Context): String? {
    return try {
      val appCtx = context.applicationContext
      val bytes = HardwareCryptoVault.readSealedBytes(
        context = appCtx,
        slotFileName = SLOT_TAMPER_LOCK,
        aadString = tamperAad(appCtx),
      ) ?: return null
      String(bytes, Charsets.UTF_8)
    } catch (_: Throwable) {
      null
    }
  }

  fun isTamperLocked(context: Context): Boolean {
    return readTamperMarker(context) != null
  }

  fun isServerSyncedLockOnly(context: Context): Boolean {
    return readTamperMarker(context)?.startsWith(PREFIX_SERVER_BAN) == true
  }

  fun getPendingTamperReport(context: Context): Pair<String, Long>? {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_PENDING_TAMPER, Context.MODE_PRIVATE)
    val reason = prefs.getString(KEY_PENDING_REASON, null)?.trim().orEmpty()
    val ts = prefs.getLong(KEY_PENDING_TS, 0L)
    return if (reason.isNotBlank()) reason to ts else null
  }

  fun clearPendingTamperReport(context: Context) {
    try {
      context.applicationContext
        .getSharedPreferences(PREFS_PENDING_TAMPER, Context.MODE_PRIVATE)
        .edit()
        .clear()
        .apply()
    } catch (_: Throwable) {
    }
  }

  internal fun clearTamperLockForRobolectric(context: Context) {
    if (!isRobolectricHost()) return
    HardwareCryptoVault.deleteSlot(context.applicationContext, SLOT_TAMPER_LOCK)
    clearPendingTamperReport(context)
    _permanentLockReason.value = null
    crackNotifSentInProcess = false
  }

  internal fun clearServerSyncedLockOnUnblock(context: Context) {
    val appCtx = context.applicationContext
    val marker = readTamperMarker(appCtx) ?: return
    if (marker.startsWith(PREFIX_SERVER_BAN)) {
      HardwareCryptoVault.deleteSlot(appCtx, SLOT_TAMPER_LOCK)
      _permanentLockReason.value = null
      crackNotifSentInProcess = false
    }
  }

  @Suppress("DEPRECATION")
  fun verifyWithReason(context: Context, activity: Activity? = null): String? {
    return try {
      val appCtx = context.applicationContext
      val existingMarker = readTamperMarker(appCtx)
      if (existingMarker != null) {
        return existingMarker.substringAfter('|').substringBeforeLast('|').ifBlank {
          "Device permanently blocked due to app tampering or crack attempt."
        }
      }
      if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
        return "Debugger detected."
      }
      if (hasActiveInstrumentationOrHooks()) {
        return "Runtime hook framework (Frida / Xposed / LSPosed) detected."
      }
      val pkgName = appCtx.packageName
      if (!RuntimeVault.isPackageDigestValid(pkgName)) {
        return "Modified package identity detected."
      }

      val resName = appCtx.getString(R.string.app_name)
      if (!RuntimeVault.isAppNameDigestValid(resName)) {
        return "Modified app identity detected."
      }

      val dbId = appCtx.getString(R.string.firestore_database_id)
      if (!RuntimeVault.isFirestoreDbDigestValid(dbId)) {
        return "Modified database configuration detected."
      }

      if (!RuntimeVault.isAdminEmailDigestValid(com.example.firebase.VipAndPresenceRepository.ADMIN_EMAIL)) {
        return "Unauthorized admin configuration modification detected."
      }

      val appInfo = appCtx.applicationInfo
      if (!BuildConfig.DEBUG && !isRobolectricHost()) {
        if ((appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
          return "Debuggable APK tampering detected."
        }
      }
      if (appInfo.className != null && appInfo.className != "android.app.Application") {
        return "Modified Application class detected."
      }
      val nonLoc = appInfo.nonLocalizedLabel?.toString()
      if (nonLoc != null && !RuntimeVault.isAppNameDigestValid(nonLoc)) {
        return "Modified manifest label detected."
      }
      if (appInfo.labelRes != 0) {
        val manifestResName = appCtx.getString(appInfo.labelRes)
        if (!RuntimeVault.isAppNameDigestValid(manifestResName)) {
          return "Modified manifest resource label detected."
        }
      }

      val pm = appCtx.packageManager
      val pmLabel = appInfo.loadLabel(pm).toString()
      if (!RuntimeVault.isAppNameDigestValid(pmLabel)) {
        return "Modified package label detected."
      }

      if (!isRobolectricHost()) {
        val certSha = getSigningCertSha256(appCtx)
        if (certSha.length != 64) {
          return "Missing APK signing certificate."
        }
        if (!BuildConfig.DEBUG && certSha in KNOWN_PUBLIC_TEST_CERTS) {
          return "Re-signed test certificate APK detected."
        }
        val cachedPinned = LocalVipVaultStore(appCtx).loadCachedGlobalConfig().pinnedCertHashes
        if (!verifyPinnedSignature(appCtx, cachedPinned)) {
          return "APK signature mismatch (re-signed clone detected)."
        }
      }

      if (!verifyManifestComponents(pm, pkgName)) {
        return "Unauthorized manifest components detected."
      }

      if (!verifyMainActivityStructure()) {
        return "Modified MainActivity bytecode detected."
      }

      if (activity != null && !verifyActivityViewTree(activity)) {
        return "Injected UI overlay detected."
      }

      if (!isRobolectricHost()) {
        if (!NativeShieldBridge.verifyNativeShield(appCtx)) {
          return "Native security shield or language integrity check failed."
        }
        if (!verifyApkNativeAndLanguageClean(appCtx)) {
          return "Unauthorized APK library, language, or bytecode injection detected."
        }
      }

      val bundle = RuntimeVault.resolveVerifiedBundle(appCtx, pmLabel, pkgName)
      if (
        bundle == null ||
        bundle.endpoints.size != 3 ||
        bundle.sealedName.isEmpty() ||
        bundle.sealedVipName.isEmpty()
      ) {
        return "Runtime vault signature verification failed."
      }
      null
    } catch (_: Throwable) {
      "Integrity verification failed."
    }
  }

  private fun verifyApkNativeAndLanguageClean(appCtx: Context): Boolean {
    return try {
      // Ensure core UI strings contain no foreign injected scripts/markup or broken language transforms
      val coreStrings = listOf(
        appCtx.getString(R.string.app_name),
        appCtx.getString(R.string.crack_lock_badge),
        appCtx.getString(R.string.crack_lock_title),
        appCtx.getString(R.string.vip_dialog_badge),
        appCtx.getString(R.string.admin_login_badge),
        appCtx.getString(R.string.update_badge),
      )
      for (s in coreStrings) {
        if (s.isBlank() || s.contains('<') || s.contains('>')) return false
      }

      // Inspect nativeLibraryDir & APK zip for suspicious injected gadget/hook .so libraries
      val nativeDir = appCtx.applicationInfo.nativeLibraryDir?.let { File(it) }
      if (nativeDir != null && nativeDir.isDirectory) {
        val libs = nativeDir.listFiles()?.map { it.name.lowercase() }.orEmpty()
        for (libName in libs) {
          if (SUSPICIOUS_MAP_MARKERS.any { libName.contains(it) }) {
            return false
          }
        }
      }

      val apkPath = appCtx.applicationInfo.sourceDir
      if (!apkPath.isNullOrBlank() && File(apkPath).isFile) {
        var hasClassesDex = false
        ZipFile(apkPath).use { zf ->
          val entries = zf.entries()
          while (entries.hasMoreElements()) {
            val name = entries.nextElement().name.lowercase()
            if (name == "classes.dex") hasClassesDex = true
            if (name.startsWith("assets/lspatch") ||
              name.contains("origin.apk") ||
              name.contains("signaturekiller")
            ) {
              return false
            }
            if (name.startsWith("lib/") && name.endsWith(".so")) {
              if (SUSPICIOUS_MAP_MARKERS.any { name.contains(it) }) {
                return false
              }
            }
          }
        }
        if (!hasClassesDex) return false
      }
      true
    } catch (_: Throwable) {
      true
    }
  }

  fun verify(context: Context, activity: Activity? = null): Boolean {
    return verifyWithReason(context, activity) == null
  }

  @Suppress("DEPRECATION")
  private fun verifyManifestComponents(pm: PackageManager, pkgName: String): Boolean {
    val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES
    val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
      pm.getPackageInfo(pkgName, flags)
    }

    val activities = pkgInfo.activities ?: return false
    if (activities.none { it.name == MainActivity::class.java.name }) {
      return false
    }
    for (act in activities) {
      if (act.name !in ALLOWED_ACTIVITIES) {
        return false
      }
    }

    val services = pkgInfo.services ?: return false
    if (services.none { it.name == PythonRunnerService::class.java.name }) {
      return false
    }
    for (svc in services) {
      if (svc.name !in ALLOWED_SERVICES) {
        return false
      }
    }

    val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
      addCategory(Intent.CATEGORY_LAUNCHER)
      `package` = pkgName
    }
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
    } else {
      pm.queryIntentActivities(launcherIntent, 0)
    }
    if (resolved.size != 1 || resolved[0].activityInfo?.name != MainActivity::class.java.name) {
      return false
    }
    return true
  }

  private fun verifyMainActivityStructure(): Boolean {
    val cls = MainActivity::class.java
    if (cls.superclass?.name != "androidx.activity.ComponentActivity") {
      return false
    }
    val ctors = cls.declaredConstructors
    if (ctors.size != 1 || ctors[0].parameterTypes.isNotEmpty()) {
      return false
    }
    for (field in cls.declaredFields) {
      val name = field.name
      if (!field.isSynthetic && name != "\$stable" && name != "\$jacocoData") {
        return false
      }
    }
    val methodNames = cls.declaredMethods
      .filterNot { it.isSynthetic || it.name == "\$jacocoInit" }
      .map { it.name }
      .toSet()
    if (methodNames != ALLOWED_MAIN_METHODS) {
      return false
    }
    return true
  }

  private fun verifyActivityViewTree(activity: Activity): Boolean {
    if (activity.javaClass != MainActivity::class.java) {
      return false
    }
    val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return true
    if (content.childCount > 1) {
      return false
    }
    if (content.childCount == 1) {
      val childClassName = content.getChildAt(0).javaClass.name
      if (childClassName != "androidx.compose.ui.platform.ComposeView") {
        return false
      }
    }
    return true
  }

  fun verifyOrExit(context: Context, activity: Activity? = null): Boolean {
    val failReason = verifyWithReason(context, activity)
    if (failReason == null) {
      return true
    }
    triggerPermanentCrackBlock(context, failReason)
    return false
  }

  fun triggerServerBanLock(context: Context, reason: String) {
    applyPermanentBlock(
      context = context,
      reason = reason,
      prefix = PREFIX_SERVER_BAN,
      reportToServer = false,
    )
  }

  fun triggerPermanentCrackBlock(context: Context, reason: String) {
    applyPermanentBlock(
      context = context,
      reason = reason,
      prefix = PREFIX_LOCAL_TAMPER,
      reportToServer = !isServerSyncedLockOnly(context),
    )
  }

  private fun applyPermanentBlock(
    context: Context,
    reason: String,
    prefix: String,
    reportToServer: Boolean,
  ) {
    val appCtx = context.applicationContext
    val cleanReason = reason.trim().ifBlank {
      "Unauthorized modification or crack attempt detected."
    }.take(180)
    try {
      if (!isTamperLocked(appCtx)) {
        val marker = "$prefix$cleanReason|${System.currentTimeMillis()}".toByteArray(Charsets.UTF_8)
        HardwareCryptoVault.writeSealedBytes(
          context = appCtx,
          slotFileName = SLOT_TAMPER_LOCK,
          aadString = tamperAad(appCtx),
          plainBytes = marker,
        )
        marker.fill(0)
      }
    } catch (_: Throwable) {
    }
    if (reportToServer) {
      try {
        appCtx.getSharedPreferences(PREFS_PENDING_TAMPER, Context.MODE_PRIVATE)
          .edit()
          .putString(KEY_PENDING_REASON, cleanReason)
          .putLong(KEY_PENDING_TS, System.currentTimeMillis())
          .apply()
      } catch (_: Throwable) {
      }
      if (!isRobolectricHost()) {
        com.example.firebase.VipAndPresenceRepository.reportTamperBanAsync(appCtx, cleanReason)
      }
    }
    try {
      for (slot in arrayOf("g_s5.bin", "v_s5.bin", "f_s5.bin", "g_s4.bin", "v_s4.bin", "f_s4.bin")) {
        HardwareCryptoVault.deleteSlot(appCtx, slot)
      }
      com.example.firebase.VipAndPresenceRepository.invalidateRamVaultSecretCache()
      PythonRuntimeManager.setVipAccessGrant(false, 0L, 0L)
      PythonRuntimeManager.requestStopFromBridgeOnly()
    } catch (_: Throwable) {
    }
    try {
      appCtx.stopService(Intent(appCtx, PythonRunnerService::class.java))
    } catch (_: Throwable) {
    }
    postCrackBlockNotification(appCtx)
    _permanentLockReason.value = cleanReason
  }

  private fun postCrackBlockNotification(appCtx: Context) {
    if (crackNotifSentInProcess) return
    crackNotifSentInProcess = true
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val perm = ContextCompat.checkSelfPermission(appCtx, android.Manifest.permission.POST_NOTIFICATIONS)
        if (perm != PackageManager.PERMISSION_GRANTED) return
      }
      val nm = appCtx.getSystemService(NotificationManager::class.java) ?: return
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
          TAMPER_NOTIF_CHANNEL_ID,
          "Security Alert",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Permanent security lock notifications"
        }
        nm.createNotificationChannel(channel)
      }
      val title = appCtx.getString(R.string.crack_lock_title)
      val body = appCtx.getString(R.string.crack_lock_message)
      val notif = NotificationCompat.Builder(appCtx, TAMPER_NOTIF_CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(false)
        .build()
      nm.notify(TAMPER_NOTIF_ID, notif)
    } catch (_: Throwable) {
    }
  }
}
