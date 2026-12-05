package com.example.security

import android.content.Context
import android.os.Build
import com.example.R
import com.example.firebase.VipAndPresenceRepository

object NativeShieldBridge {

  @Volatile
  private var loaded: Boolean = false

  @Volatile
  private var loadAttempted: Boolean = false

  fun isRobolectricHost(): Boolean {
    return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
  }

  @Synchronized
  fun ensureLoaded(): Boolean {
    if (isRobolectricHost()) return true
    if (loaded) return true
    if (loadAttempted) return loaded
    loadAttempted = true
    loaded = try {
      System.loadLibrary("ariyan_shield")
      true
    } catch (_: Throwable) {
      false
    }
    return loaded
  }

  fun buildLanguageDigestInput(context: Context): String {
    val appCtx = context.applicationContext
    return listOf(
      appCtx.getString(R.string.app_name),
      appCtx.getString(R.string.crack_lock_badge),
      appCtx.getString(R.string.crack_lock_title),
      appCtx.getString(R.string.vip_dialog_badge),
      appCtx.getString(R.string.admin_login_badge),
      appCtx.getString(R.string.update_badge),
    ).joinToString("|")
  }

  fun verifyNativeShield(context: Context): Boolean {
    if (isRobolectricHost()) return true
    if (!ensureLoaded()) return false
    return try {
      if (nativeProbe() != 0) return false
      val appCtx = context.applicationContext
      val lut = appCtx.assets.open("cyber_lut.dat").use { it.readBytes() }
      val pkgName = appCtx.packageName
      val appName = appCtx.getString(R.string.app_name)
      val dbId = appCtx.getString(R.string.firestore_database_id)
      val adminEmail = VipAndPresenceRepository.ADMIN_EMAIL
      val langBundle = buildLanguageDigestInput(appCtx)
      nativeVerifyIdentity(pkgName, appName, dbId, adminEmail, langBundle, lut)
    } catch (_: Throwable) {
      false
    }
  }

  fun unsealNativeEndpoints(appName: String, packageName: String, lut: ByteArray): Array<String>? {
    if (isRobolectricHost()) return null
    if (!ensureLoaded()) return null
    return try {
      nativeUnsealEndpoints(appName, packageName, lut)
    } catch (_: Throwable) {
      null
    }
  }

  fun unsealNativeSlot(appName: String, packageName: String, lut: ByteArray, slotIdx: Int): ByteArray? {
    if (isRobolectricHost()) return null
    if (!ensureLoaded()) return null
    return try {
      nativeUnsealSlot(appName, packageName, lut, slotIdx)
    } catch (_: Throwable) {
      null
    }
  }

  @JvmStatic
  private external fun nativeProbe(): Int

  @JvmStatic
  private external fun nativeVerifyIdentity(
    pkgName: String,
    appName: String,
    dbId: String,
    adminEmail: String,
    langBundle: String,
    lutBytes: ByteArray,
  ): Boolean

  @JvmStatic
  private external fun nativeUnsealEndpoints(
    appName: String,
    pkgName: String,
    lutBytes: ByteArray,
  ): Array<String>?

  @JvmStatic
  private external fun nativeUnsealSlot(
    appName: String,
    pkgName: String,
    lutBytes: ByteArray,
    slotIdx: Int,
  ): ByteArray?
}
