package com.example.firebase

import android.content.Context
import android.os.SystemClock
import com.example.python.HardwareCryptoVault
import com.example.python.IntegrityGuard
import com.google.firebase.Timestamp
import java.util.Date
import org.json.JSONArray
import org.json.JSONObject

data class SignedVipGrant(
  val keyId: String,
  val redeemedAtMs: Long,
  val expiresAtMs: Long,
  val durationHours: Long,
  val totalDurationSeconds: Long,
  val serverClockOffsetMs: Long,
  val anchorServerMs: Long,
  val anchorElapsedMs: Long,
)

class LocalVipVaultStore(context: Context) {
  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  @Volatile
  private var lastWallTouchMs: Long = 0L

  init {
    purgeLegacyPlaintextVipPrefs()
    purgeDeviceArchivePasswordCaches()
  }

  private fun purgeLegacyPlaintextVipPrefs() {
    val hasLegacy = prefs.contains("grant_key") ||
      prefs.contains("grant_expires_ms") ||
      prefs.contains("grant_sig")
    if (hasLegacy) {
      prefs.edit()
        .remove("grant_key")
        .remove("grant_redeemed_ms")
        .remove("grant_expires_ms")
        .remove("grant_duration_hours")
        .remove("grant_offset_ms")
        .remove("grant_anchor_server_ms")
        .remove("grant_anchor_elapsed_ms")
        .remove("grant_last_wall_ms")
        .remove("grant_sig")
        .apply()
    }
  }

  private fun vaultAad(deviceId: String, slotName: String): String {
    val certSha = IntegrityGuard.getSigningCertSha256(appContext)
    return "${appContext.packageName}|$slotName|$certSha|$deviceId"
  }

  fun saveVipGrant(
    deviceId: String,
    keyId: String,
    redeemedAtMs: Long,
    expiresAtMs: Long,
    durationHours: Long,
    serverClockOffsetMs: Long,
    anchorServerMs: Long,
    anchorElapsedMs: Long,
  ): SignedVipGrant {
    val safeHours = durationHours.coerceIn(1L, MAX_VIP_HOURS)
    val maxAllowedSpanMs = safeHours * 3_600_000L + 60_000L
    val clampedExpiresAtMs = if (expiresAtMs > redeemedAtMs + maxAllowedSpanMs) {
      redeemedAtMs + safeHours * 3_600_000L
    } else {
      expiresAtMs
    }
    val nowWall = System.currentTimeMillis()
    val totalSec = safeHours * 3600L

    val json = JSONObject().apply {
      put("deviceId", deviceId)
      put("keyId", keyId)
      put("redeemedAtMs", redeemedAtMs)
      put("expiresAtMs", clampedExpiresAtMs)
      put("durationHours", safeHours)
      put("offsetMs", serverClockOffsetMs)
      put("anchorServerMs", anchorServerMs)
      put("anchorElapsedMs", anchorElapsedMs)
      put("lastWallMs", nowWall)
    }.toString()

    HardwareCryptoVault.writeSealedBytes(
      context = appContext,
      slotFileName = SLOT_VIP_GRANT,
      aadString = vaultAad(deviceId, SLOT_VIP_GRANT),
      plainBytes = json.toByteArray(Charsets.UTF_8),
    )
    lastWallTouchMs = nowWall

    return SignedVipGrant(
      keyId = keyId,
      redeemedAtMs = redeemedAtMs,
      expiresAtMs = clampedExpiresAtMs,
      durationHours = safeHours,
      totalDurationSeconds = totalSec,
      serverClockOffsetMs = serverClockOffsetMs,
      anchorServerMs = anchorServerMs,
      anchorElapsedMs = anchorElapsedMs,
    )
  }

  fun loadValidVipGrant(deviceId: String): SignedVipGrant? {
    purgeLegacyPlaintextVipPrefs()
    val rawBytes = HardwareCryptoVault.readSealedBytes(
      context = appContext,
      slotFileName = SLOT_VIP_GRANT,
      aadString = vaultAad(deviceId, SLOT_VIP_GRANT),
    ) ?: return null

    return try {
      val jsonStr = String(rawBytes, Charsets.UTF_8)
      rawBytes.fill(0)
      val obj = JSONObject(jsonStr)
      val storedDeviceId = obj.optString("deviceId", "")
      val keyId = obj.optString("keyId", "")
      val redeemedAtMs = obj.optLong("redeemedAtMs", 0L)
      val expiresAtMs = obj.optLong("expiresAtMs", 0L)
      val durationHours = obj.optLong("durationHours", 0L)
      val storedWallMs = obj.optLong("lastWallMs", 0L)
      val savedOffset = obj.optLong("offsetMs", 0L)
      val savedAnchorServer = obj.optLong("anchorServerMs", 0L)
      val savedAnchorElapsed = obj.optLong("anchorElapsedMs", 0L)

      if (
        storedDeviceId != deviceId ||
        keyId.isBlank() ||
        redeemedAtMs <= 0L ||
        expiresAtMs <= redeemedAtMs ||
        durationHours !in 1L..MAX_VIP_HOURS
      ) {
        clearVipGrant()
        return null
      }

      val maxSpanMs = MAX_VIP_HOURS * 3_600_000L + 60_000L
      val grantedSpanMs = durationHours * 3_600_000L + 60_000L
      if ((expiresAtMs - redeemedAtMs) > maxSpanMs || (expiresAtMs - redeemedAtMs) > grantedSpanMs) {
        clearVipGrant()
        return null
      }

      val nowWall = System.currentTimeMillis()
      if (storedWallMs > 0L && nowWall + CLOCK_ROLLBACK_TOLERANCE_MS < storedWallMs) {
        clearVipGrant()
        return null
      }

      val currentElapsed = SystemClock.elapsedRealtime()
      val wallEstimate = nowWall + savedOffset
      val monotonicEstimate = if (
        savedAnchorServer > 0L &&
        savedAnchorElapsed > 0L &&
        currentElapsed >= savedAnchorElapsed
      ) {
        savedAnchorServer + (currentElapsed - savedAnchorElapsed)
      } else {
        0L
      }
      val effectiveNow = maxOf(wallEstimate, monotonicEstimate)
      val remainingMs = expiresAtMs - effectiveNow
      if (remainingMs <= 0L || remainingMs > maxSpanMs) {
        clearVipGrant()
        return null
      }

      if (nowWall - lastWallTouchMs > 60_000L && nowWall > storedWallMs) {
        lastWallTouchMs = nowWall
        obj.put("lastWallMs", nowWall)
        HardwareCryptoVault.writeSealedBytes(
          context = appContext,
          slotFileName = SLOT_VIP_GRANT,
          aadString = vaultAad(deviceId, SLOT_VIP_GRANT),
          plainBytes = obj.toString().toByteArray(Charsets.UTF_8),
        )
      }

      SignedVipGrant(
        keyId = keyId,
        redeemedAtMs = redeemedAtMs,
        expiresAtMs = expiresAtMs,
        durationHours = durationHours,
        totalDurationSeconds = durationHours * 3600L,
        serverClockOffsetMs = savedOffset,
        anchorServerMs = if (savedAnchorServer > 0L && currentElapsed >= savedAnchorElapsed) savedAnchorServer else effectiveNow,
        anchorElapsedMs = if (savedAnchorServer > 0L && currentElapsed >= savedAnchorElapsed) savedAnchorElapsed else currentElapsed,
      )
    } catch (_: Throwable) {
      clearVipGrant()
      null
    }
  }

  fun clearVipGrant() {
    purgeLegacyPlaintextVipPrefs()
    HardwareCryptoVault.deleteSlot(appContext, SLOT_VIP_GRANT)
    purgeDeviceArchivePasswordCaches()
  }

  fun purgeDeviceArchivePasswordCaches() {
    HardwareCryptoVault.deleteSlot(appContext, SLOT_FREE_ARCHIVE_SECRET)
    HardwareCryptoVault.deleteSlot(appContext, SLOT_VIP_ARCHIVE_SECRET)
  }

  fun saveAdminVercelDraft(deviceId: String, draft: VercelAdminSecrets) {
    if (deviceId.isBlank()) return
    val json = JSONObject().apply {
      put("endpointUrl", draft.endpointUrl.trim())
      put("certPinsCsv", draft.certPinsCsv.trim())
      put("hmacSecret", draft.hmacSecret.trim())
      put("requestPass", draft.requestPass.trim())
      put("adminSecret", draft.adminSecret.trim())
      put("masterKey", draft.masterKey.trim())
      put("usingBuiltinPassport", draft.usingBuiltinPassport)
      put("passportVersion", 2)
    }.toString()
    HardwareCryptoVault.writeSealedBytes(
      context = appContext,
      slotFileName = SLOT_ADMIN_VERCEL_DRAFT,
      aadString = vaultAad(deviceId, SLOT_ADMIN_VERCEL_DRAFT),
      plainBytes = json.toByteArray(Charsets.UTF_8),
    )
  }

  fun loadAdminVercelDraft(deviceId: String): VercelAdminSecrets? {
    if (deviceId.isBlank()) return null
    val raw = HardwareCryptoVault.readSealedBytes(
      context = appContext,
      slotFileName = SLOT_ADMIN_VERCEL_DRAFT,
      aadString = vaultAad(deviceId, SLOT_ADMIN_VERCEL_DRAFT),
    ) ?: return null
    return try {
      val text = String(raw, Charsets.UTF_8)
      raw.fill(0)
      val obj = JSONObject(text)
      val passportVer = obj.optInt("passportVersion", 1)
      val certPins = obj.optString("certPinsCsv", "")
      // Automatically migrate legacy v1 unverified random drafts to v2 Built-in .so Hidden Passport
      val useBuiltin = if (passportVer < 2 && certPins.isBlank()) {
        true
      } else {
        obj.optBoolean("usingBuiltinPassport", true)
      }
      VercelAdminSecrets(
        endpointUrl = obj.optString("endpointUrl", ""),
        certPinsCsv = certPins,
        hmacSecret = obj.optString("hmacSecret", ""),
        requestPass = obj.optString("requestPass", ""),
        adminSecret = obj.optString("adminSecret", ""),
        masterKey = obj.optString("masterKey", ""),
        usingBuiltinPassport = useBuiltin,
      )
    } catch (_: Throwable) {
      null
    }
  }

  fun clearAdminVercelDraft() {
    HardwareCryptoVault.deleteSlot(appContext, SLOT_ADMIN_VERCEL_DRAFT)
  }

  fun saveGlobalConfig(config: GlobalAppConfigRecord) {
    val obj = JSONObject().apply {
      put("maintenanceMode", config.maintenanceMode)
      put("maintenanceMessage", config.maintenanceMessage)
      put("vipOnlyLaunch", config.vipOnlyLaunch)
      put("terminalInputLocked", config.terminalInputLocked)
      put("blockNewRedemptions", config.blockNewRedemptions)
      put("allowDismissUpdate", config.allowDismissUpdate)
      put("forceUpdateTitle", config.forceUpdateTitle)
      put("announcement", config.announcement)
      put("bannerAccent", config.bannerAccent)
      put("forceUpdateUrl", config.forceUpdateUrl)
      put("supportUrl", config.supportUrl)
      put("channelUrl", config.channelUrl)
      put("appTitleOverride", config.appTitleOverride)
      put("appSubtitleOverride", config.appSubtitleOverride)
      put("terminalFontSizeSp", config.terminalFontSizeSp)
      put("maxTerminalLines", config.maxTerminalLines)
      put("autoClearTopLogs", config.autoClearTopLogs)
      put("terminalLineSpacing", config.terminalLineSpacing)
      put("showLineNumbers", config.showLineNumbers)
      put("terminalWordWrap", config.terminalWordWrap)
      put("showCopyLogBtn", config.showCopyLogBtn)
      put("confirmDeleteAccount", config.confirmDeleteAccount)
      put("lightingMode", config.lightingMode)
      put("vipWingsEnabled", config.vipWingsEnabled)
      put("vipWelcomeNote", config.vipWelcomeNote)
      put("macro1Label", config.macro1Label)
      put("macro1Command", config.macro1Command)
      put("macro2Label", config.macro2Label)
      put("macro2Command", config.macro2Command)
      put("showLiveCounter", config.showLiveCounter)
      put("allowFloatingWindow", config.allowFloatingWindow)
      put("showQuickMacros", config.showQuickMacros)
      put("showDeleteAccountBtn", config.showDeleteAccountBtn)
      put("autoScrollTerminal", config.autoScrollTerminal)
      put("autoClearOnRestart", config.autoClearOnRestart)
      put("compactHeaderMode", config.compactHeaderMode)
      put("freeVaultVersion", config.freeVaultVersion)
      put("vipVaultVersion", config.vipVaultVersion)
      put("pinnedCertHashes", config.pinnedCertHashes)
      put("vercelApiUrl", config.vercelApiUrl)
      put("vercelCertPins", config.vercelCertPins)
      put("vercelHmacKey", config.vercelHmacKey)
      put("vercelRequestPass", config.vercelRequestPass)
      put("minAppVersionCode", config.minAppVersionCode)
    }
    val editor = prefs.edit()
      .putString(K_CONFIG_JSON, obj.toString())
      .putLong(K_CONFIG_FETCHED_MS, System.currentTimeMillis())
    if (config.vercelApiUrl.isNotBlank() && config.vercelCertPins.isNotBlank()) {
      editor
        .putString(K_VERCEL_ARMED_URL, config.vercelApiUrl.trim())
        .putString(K_VERCEL_ARMED_PINS, config.vercelCertPins.trim())
    }
    editor.apply()
  }

  fun loadArmedVercelEndpoint(): Pair<String, String> {
    val cfg = loadCachedGlobalConfig()
    val url = cfg.vercelApiUrl.ifBlank { prefs.getString(K_VERCEL_ARMED_URL, "").orEmpty() }.trim()
    val pins = cfg.vercelCertPins.ifBlank { prefs.getString(K_VERCEL_ARMED_PINS, "").orEmpty() }.trim()
    return url to pins
  }

  fun loadCachedGlobalConfig(): GlobalAppConfigRecord {
    val raw = prefs.getString(K_CONFIG_JSON, null) ?: return GlobalAppConfigRecord()
    return try {
      val obj = JSONObject(raw)
      GlobalAppConfigRecord(
        maintenanceMode = obj.optBoolean("maintenanceMode", false),
        maintenanceMessage = obj.optString("maintenanceMessage", ""),
        vipOnlyLaunch = obj.optBoolean("vipOnlyLaunch", false),
        terminalInputLocked = obj.optBoolean("terminalInputLocked", false),
        blockNewRedemptions = obj.optBoolean("blockNewRedemptions", false),
        allowDismissUpdate = obj.optBoolean("allowDismissUpdate", true),
        forceUpdateTitle = obj.optString("forceUpdateTitle", ""),
        announcement = obj.optString("announcement", ""),
        bannerAccent = obj.optString("bannerAccent", "GOLD"),
        forceUpdateUrl = obj.optString("forceUpdateUrl", ""),
        supportUrl = obj.optString("supportUrl", ""),
        channelUrl = obj.optString("channelUrl", ""),
        appTitleOverride = obj.optString("appTitleOverride", ""),
        appSubtitleOverride = obj.optString("appSubtitleOverride", ""),
        terminalFontSizeSp = obj.optInt("terminalFontSizeSp", 9).coerceIn(8, 16),
        maxTerminalLines = obj.optInt("maxTerminalLines", 120).coerceIn(60, 2000),
        autoClearTopLogs = obj.optBoolean("autoClearTopLogs", true),
        terminalLineSpacing = obj.optString("terminalLineSpacing", "NORMAL"),
        showLineNumbers = obj.optBoolean("showLineNumbers", false),
        terminalWordWrap = obj.optBoolean("terminalWordWrap", false),
        showCopyLogBtn = obj.optBoolean("showCopyLogBtn", true),
        confirmDeleteAccount = obj.optBoolean("confirmDeleteAccount", true),
        lightingMode = obj.optString("lightingMode", "STANDARD"),
        vipWingsEnabled = obj.optBoolean("vipWingsEnabled", true),
        vipWelcomeNote = obj.optString("vipWelcomeNote", ""),
        macro1Label = obj.optString("macro1Label", "Input 1"),
        macro1Command = obj.optString("macro1Command", "1"),
        macro2Label = obj.optString("macro2Label", "Input 2"),
        macro2Command = obj.optString("macro2Command", "2"),
        showLiveCounter = obj.optBoolean("showLiveCounter", false),
        allowFloatingWindow = obj.optBoolean("allowFloatingWindow", true),
        showQuickMacros = obj.optBoolean("showQuickMacros", true),
        showDeleteAccountBtn = obj.optBoolean("showDeleteAccountBtn", true),
        autoScrollTerminal = obj.optBoolean("autoScrollTerminal", true),
        autoClearOnRestart = obj.optBoolean("autoClearOnRestart", false),
        compactHeaderMode = obj.optBoolean("compactHeaderMode", false),
        freeVaultVersion = obj.optLong("freeVaultVersion", 0L).coerceAtLeast(0L),
        vipVaultVersion = obj.optLong("vipVaultVersion", 0L).coerceAtLeast(0L),
        pinnedCertHashes = obj.optString("pinnedCertHashes", ""),
        vercelApiUrl = obj.optString("vercelApiUrl", ""),
        vercelCertPins = obj.optString("vercelCertPins", ""),
        vercelHmacKey = obj.optString("vercelHmacKey", ""),
        vercelRequestPass = obj.optString("vercelRequestPass", ""),
        minAppVersionCode = obj.optInt("minAppVersionCode", 5).coerceAtLeast(5),
      )
    } catch (_: Exception) {
      GlobalAppConfigRecord()
    }
  }

  fun isConfigCacheFresh(ttlMs: Long = CONFIG_TTL_MS): Boolean {
    val ts = prefs.getLong(K_CONFIG_FETCHED_MS, 0L)
    return ts > 0L && (System.currentTimeMillis() - ts) in 0L..ttlMs
  }

  fun saveVipFreePost(post: VipFreePostRecord) {
    val obj = JSONObject().apply {
      put("enabled", post.enabled)
      put("title", post.title)
      put("content", post.content)
      put("linkUrl", post.linkUrl)
    }
    prefs.edit()
      .putString(K_POST_JSON, obj.toString())
      .putLong(K_POST_FETCHED_MS, System.currentTimeMillis())
      .apply()
  }

  fun loadCachedVipFreePost(): VipFreePostRecord {
    val raw = prefs.getString(K_POST_JSON, null) ?: return VipFreePostRecord()
    return try {
      val obj = JSONObject(raw)
      VipFreePostRecord(
        enabled = obj.optBoolean("enabled", false),
        title = obj.optString("title", "vip key free"),
        content = obj.optString("content", ""),
        linkUrl = obj.optString("linkUrl", ""),
      )
    } catch (_: Exception) {
      VipFreePostRecord()
    }
  }

  fun isPostCacheFresh(ttlMs: Long = POST_TTL_MS): Boolean {
    val ts = prefs.getLong(K_POST_FETCHED_MS, 0L)
    return ts > 0L && (System.currentTimeMillis() - ts) in 0L..ttlMs
  }

  fun saveBlockedStatus(blocked: Boolean, reason: String) {
    prefs.edit()
      .putBoolean(K_BLOCKED_FLAG, blocked)
      .putString(K_BLOCKED_REASON, reason.take(200))
      .putLong(K_BLOCKED_FETCHED_MS, System.currentTimeMillis())
      .apply()
  }

  fun loadCachedBlockedStatus(): Pair<Boolean, String> {
    return prefs.getBoolean(K_BLOCKED_FLAG, false) to prefs.getString(K_BLOCKED_REASON, "").orEmpty()
  }

  fun isBlockedCacheFresh(ttlMs: Long = BLOCKED_TTL_MS): Boolean {
    val ts = prefs.getLong(K_BLOCKED_FETCHED_MS, 0L)
    return ts > 0L && (System.currentTimeMillis() - ts) in 0L..ttlMs
  }

  fun shouldCheckInUser(vipActive: Boolean, appVersion: String): Boolean {
    val lastCheckIn = prefs.getLong(K_USER_CHECKIN_MS, 0L)
    val lastVip = prefs.getBoolean(K_USER_CHECKIN_VIP, false)
    val lastVer = prefs.getString(K_USER_CHECKIN_VER, "").orEmpty()
    if (lastCheckIn <= 0L) return true
    if (lastVip != vipActive || lastVer != appVersion) return true
    val age = System.currentTimeMillis() - lastCheckIn
    return age !in 0L..USER_CHECKIN_TTL_MS
  }

  fun markUserCheckedIn(vipActive: Boolean, appVersion: String) {
    prefs.edit()
      .putLong(K_USER_CHECKIN_MS, System.currentTimeMillis())
      .putBoolean(K_USER_CHECKIN_VIP, vipActive)
      .putString(K_USER_CHECKIN_VER, appVersion)
      .apply()
  }

  fun saveUserDirectory(users: List<AppUserRecord>): Long {
    val nowMs = System.currentTimeMillis()
    val arr = JSONArray()
    users.take(150).forEach { user ->
      arr.put(
        JSONObject().apply {
          put("id", user.id.ifBlank { user.deviceId })
          put("deviceId", user.deviceId.ifBlank { user.id })
          put("deviceName", user.deviceName)
          put("appVersion", user.appVersion)
          put("vipActive", user.vipActive)
          put("firstSeenMs", user.firstSeenAt?.toDate()?.time ?: 0L)
          put("lastSeenMs", user.lastSeenAt?.toDate()?.time ?: 0L)
        },
      )
    }
    prefs.edit()
      .putString(K_USERS_DIR_JSON, arr.toString())
      .putLong(K_USERS_DIR_FETCHED_MS, nowMs)
      .apply()
    return nowMs
  }

  fun loadCachedUserDirectory(): List<AppUserRecord> {
    val raw = prefs.getString(K_USERS_DIR_JSON, null) ?: return emptyList()
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val devId = obj.optString("deviceId", "")
          if (devId.isBlank()) continue
          val firstMs = obj.optLong("firstSeenMs", 0L)
          val lastMs = obj.optLong("lastSeenMs", 0L)
          add(
            AppUserRecord(
              id = obj.optString("id", devId),
              deviceId = devId,
              deviceName = obj.optString("deviceName", "Android Device"),
              appVersion = obj.optString("appVersion", "5.0"),
              vipActive = obj.optBoolean("vipActive", false),
              firstSeenAt = if (firstMs > 0L) Timestamp(Date(firstMs)) else null,
              lastSeenAt = if (lastMs > 0L) Timestamp(Date(lastMs)) else null,
            ),
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun getUserDirectoryCachedAtMs(): Long = prefs.getLong(K_USERS_DIR_FETCHED_MS, 0L)

  fun isUserDirectoryCacheFresh(ttlMs: Long = USER_DIRECTORY_TTL_MS): Boolean {
    val ts = prefs.getLong(K_USERS_DIR_FETCHED_MS, 0L)
    return ts > 0L && (System.currentTimeMillis() - ts) in 0L..ttlMs
  }

  companion object {
    const val MAX_VIP_HOURS = 720L

    private const val PREFS_NAME = "vip_grant_v5_prefs"
    private const val SLOT_VIP_GRANT = "g_s5.bin"
    private const val SLOT_FREE_ARCHIVE_SECRET = "f_s5.bin"
    private const val SLOT_VIP_ARCHIVE_SECRET = "v_s5.bin"
    private const val SLOT_ADMIN_VERCEL_DRAFT = "av5_d.bin"

    private const val K_CONFIG_JSON = "cached_config_json"
    private const val K_CONFIG_FETCHED_MS = "cached_config_ms"
    private const val K_POST_JSON = "cached_post_json"
    private const val K_POST_FETCHED_MS = "cached_post_ms"
    private const val K_BLOCKED_FLAG = "cached_blocked"
    private const val K_BLOCKED_REASON = "cached_blocked_reason"
    private const val K_BLOCKED_FETCHED_MS = "cached_blocked_ms"

    private const val K_USER_CHECKIN_MS = "user_checkin_ms"
    private const val K_USER_CHECKIN_VIP = "user_checkin_vip"
    private const val K_USER_CHECKIN_VER = "user_checkin_ver"
    private const val K_USERS_DIR_JSON = "cached_users_dir_json"
    private const val K_USERS_DIR_FETCHED_MS = "cached_users_dir_ms"
    private const val K_VERCEL_ARMED_URL = "armed_vercel_url"
    private const val K_VERCEL_ARMED_PINS = "armed_vercel_pins"

    const val CONFIG_TTL_MS = 9_000_000L
    const val POST_TTL_MS = 9_000_000L
    const val BLOCKED_TTL_MS = 9_000_000L
    const val USER_DIRECTORY_TTL_MS = 9_000_000L
    const val USER_CHECKIN_TTL_MS = 24L * 3_600_000L
    private const val CLOCK_ROLLBACK_TOLERANCE_MS = 180_000L
  }
}
