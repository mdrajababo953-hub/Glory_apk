package com.example.python

import android.content.Context
import android.util.Base64
import com.example.security.NativeShieldBridge
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal class VerifiedRuntimeBundle(
  val endpoints: Array<String>,
  val sealedName: ByteArray,
  val sealedVipName: ByteArray,
)

internal data class BuiltinGatewayCredentials(
  val hmacSecret: String,
  val requestPass: String,
  val adminSecret: String,
  val masterKey: String,
)

internal object RuntimeVault {
  private const val LUT_ASSET_NAME = "cyber_lut.dat"
  private const val LUT_SIZE = 4096
  private const val GCM_TAG_BITS = 128
  private const val GCM_IV_LEN = 12

  private val secureRandom = SecureRandom()

  private val SEED = byteArrayOf(
    0xE4.toByte(), 0x75.toByte(), 0xEB.toByte(), 0x3A.toByte(), 0x16.toByte(), 0x03.toByte(), 0xA8.toByte(), 0x38.toByte(),
    0xA2.toByte(), 0x44.toByte(), 0x0C.toByte(), 0x7C.toByte(), 0xFE.toByte(), 0x68.toByte(), 0xD6.toByte(), 0x10.toByte(),
    0x8D.toByte(), 0x6E.toByte(), 0x88.toByte(), 0x81.toByte(), 0x43.toByte(), 0x09.toByte(), 0xAC.toByte(), 0xCC.toByte(),
    0x61.toByte(), 0x23.toByte(), 0x5D.toByte(), 0x2D.toByte(), 0x02.toByte(), 0x06.toByte(), 0xC2.toByte(), 0x45.toByte(),
  )

  private val HASH_APP_NAME = byteArrayOf(
    0xB7.toByte(), 0x3F.toByte(), 0xC0.toByte(), 0xAA.toByte(), 0x3C.toByte(), 0xBF.toByte(), 0x91.toByte(), 0x94.toByte(),
    0xC1.toByte(), 0x8E.toByte(), 0x6A.toByte(), 0xA4.toByte(), 0xF9.toByte(), 0x0C.toByte(), 0x16.toByte(), 0x13.toByte(),
    0xCE.toByte(), 0x54.toByte(), 0xCB.toByte(), 0x4D.toByte(), 0xD5.toByte(), 0xED.toByte(), 0xC3.toByte(), 0x5F.toByte(),
    0x2F.toByte(), 0x83.toByte(), 0x4C.toByte(), 0x22.toByte(), 0xA8.toByte(), 0x1E.toByte(), 0x5F.toByte(), 0xAE.toByte(),
  )

  private val HASH_PKG_NAME = byteArrayOf(
    0x62.toByte(), 0x9B.toByte(), 0x47.toByte(), 0x81.toByte(), 0x1D.toByte(), 0x81.toByte(), 0x27.toByte(), 0xF8.toByte(),
    0xFB.toByte(), 0x28.toByte(), 0x5F.toByte(), 0x18.toByte(), 0x16.toByte(), 0x64.toByte(), 0xF4.toByte(), 0xD4.toByte(),
    0x71.toByte(), 0xB9.toByte(), 0xED.toByte(), 0xF2.toByte(), 0xA4.toByte(), 0x30.toByte(), 0x0E.toByte(), 0x64.toByte(),
    0x7A.toByte(), 0x22.toByte(), 0x2C.toByte(), 0x7D.toByte(), 0x9C.toByte(), 0xB8.toByte(), 0x0F.toByte(), 0x5E.toByte(),
  )

  private val HASH_COMBINED = byteArrayOf(
    0xAF.toByte(), 0x67.toByte(), 0x5B.toByte(), 0x22.toByte(), 0xE3.toByte(), 0x28.toByte(), 0x0C.toByte(), 0x7F.toByte(),
    0x21.toByte(), 0x0F.toByte(), 0x77.toByte(), 0x6A.toByte(), 0xA0.toByte(), 0x49.toByte(), 0xDB.toByte(), 0x00.toByte(),
    0xBD.toByte(), 0xBC.toByte(), 0x28.toByte(), 0x9D.toByte(), 0x21.toByte(), 0x45.toByte(), 0x50.toByte(), 0x8B.toByte(),
    0x35.toByte(), 0xDC.toByte(), 0xD3.toByte(), 0xB5.toByte(), 0x16.toByte(), 0x26.toByte(), 0xCC.toByte(), 0x8E.toByte(),
  )

  private val PRIMARY_DATA = byteArrayOf(
    0xA0.toByte(), 0xA8.toByte(), 0xDF.toByte(), 0x21.toByte(), 0xA4.toByte(), 0xC7.toByte(), 0x2A.toByte(), 0x73.toByte(),
    0x7B.toByte(), 0xEA.toByte(), 0x75.toByte(), 0x94.toByte(), 0x2E.toByte(), 0x3C.toByte(), 0x53.toByte(), 0xE7.toByte(),
    0x28.toByte(), 0x75.toByte(), 0x0E.toByte(), 0x98.toByte(), 0x30.toByte(), 0x6F.toByte(), 0xD9.toByte(), 0xEE.toByte(),
    0xF1.toByte(), 0x48.toByte(), 0xE3.toByte(), 0xF6.toByte(), 0x62.toByte(), 0x5A.toByte(), 0x0F.toByte(), 0xBA.toByte(),
    0x0A.toByte(), 0xEA.toByte(), 0xC9.toByte(), 0x66.toByte(), 0x58.toByte(), 0x44.toByte(), 0x40.toByte(), 0xE3.toByte(),
    0x39.toByte(), 0x67.toByte(), 0x23.toByte(), 0x2D.toByte(), 0x44.toByte(), 0x81.toByte(), 0x84.toByte(), 0x5A.toByte(),
    0xE3.toByte(), 0xD2.toByte(), 0xCF.toByte(), 0x0C.toByte(), 0x8D.toByte(), 0x06.toByte(), 0xD7.toByte(), 0x99.toByte(),
    0x95.toByte(), 0x73.toByte(), 0xF7.toByte(), 0x73.toByte(), 0x5E.toByte(), 0xF9.toByte(), 0x49.toByte(), 0x7E.toByte(),
    0xDF.toByte(), 0xD7.toByte(), 0x0C.toByte(), 0x1C.toByte(), 0xCF.toByte(), 0x42.toByte(), 0xCF.toByte(), 0x8F.toByte(),
    0x11.toByte(), 0x12.toByte(), 0xFA.toByte(), 0x8F.toByte(), 0x84.toByte(), 0xB7.toByte(),
  )

  private val HASH_PRIMARY = byteArrayOf(
    0x8B.toByte(), 0x60.toByte(), 0x0C.toByte(), 0x76.toByte(), 0xD8.toByte(), 0xE0.toByte(), 0xDE.toByte(), 0x3D.toByte(),
    0x77.toByte(), 0x92.toByte(), 0x2F.toByte(), 0x80.toByte(), 0x83.toByte(), 0x7E.toByte(), 0x6C.toByte(), 0x55.toByte(),
    0x0A.toByte(), 0xFA.toByte(), 0x5B.toByte(), 0x0A.toByte(), 0x7C.toByte(), 0xDC.toByte(), 0x61.toByte(), 0x81.toByte(),
    0x02.toByte(), 0x80.toByte(), 0xCF.toByte(), 0x2B.toByte(), 0x7D.toByte(), 0xC3.toByte(), 0x68.toByte(), 0x90.toByte(),
  )

  private val SECONDARY_DATA = byteArrayOf(
    0x4D.toByte(), 0xBE.toByte(), 0x23.toByte(), 0xC2.toByte(), 0x9B.toByte(), 0xA8.toByte(), 0xE5.toByte(), 0x39.toByte(),
    0xA8.toByte(), 0xC0.toByte(), 0x83.toByte(), 0x17.toByte(), 0x7C.toByte(), 0xD0.toByte(), 0xB2.toByte(), 0x5E.toByte(),
    0xF7.toByte(), 0x74.toByte(), 0xC9.toByte(), 0xA3.toByte(), 0xA2.toByte(), 0x32.toByte(), 0x2A.toByte(), 0x4C.toByte(),
    0xC9.toByte(), 0x33.toByte(), 0x81.toByte(), 0x0D.toByte(), 0xE1.toByte(), 0xE8.toByte(), 0x92.toByte(), 0xA4.toByte(),
    0xD4.toByte(), 0x3C.toByte(), 0xF6.toByte(), 0xC1.toByte(), 0x44.toByte(), 0x74.toByte(), 0xFD.toByte(), 0x86.toByte(),
    0x6A.toByte(), 0x1F.toByte(), 0x41.toByte(), 0x53.toByte(), 0x5B.toByte(), 0x47.toByte(), 0xE6.toByte(), 0x76.toByte(),
    0x0B.toByte(), 0x28.toByte(), 0x9C.toByte(), 0x6C.toByte(), 0xC9.toByte(), 0xDD.toByte(), 0x87.toByte(), 0xF6.toByte(),
    0x9D.toByte(), 0x14.toByte(), 0x77.toByte(), 0x6B.toByte(), 0xD2.toByte(), 0xFA.toByte(), 0xCC.toByte(), 0xE8.toByte(),
    0xFE.toByte(), 0xA7.toByte(), 0x42.toByte(), 0x28.toByte(), 0x5F.toByte(), 0x90.toByte(), 0xCD.toByte(), 0xE7.toByte(),
    0xDE.toByte(), 0x82.toByte(), 0x66.toByte(), 0x9D.toByte(), 0x62.toByte(), 0x4B.toByte(), 0x89.toByte(), 0x8C.toByte(),
  )

  private val HASH_SECONDARY = byteArrayOf(
    0x4C.toByte(), 0xE5.toByte(), 0x80.toByte(), 0xA4.toByte(), 0x18.toByte(), 0xC4.toByte(), 0x8E.toByte(), 0x0D.toByte(),
    0xA5.toByte(), 0xF3.toByte(), 0xB6.toByte(), 0x4E.toByte(), 0xB3.toByte(), 0xB8.toByte(), 0x23.toByte(), 0x43.toByte(),
    0x07.toByte(), 0x59.toByte(), 0x96.toByte(), 0x27.toByte(), 0xBF.toByte(), 0xD8.toByte(), 0xFA.toByte(), 0x6D.toByte(),
    0x33.toByte(), 0x48.toByte(), 0x62.toByte(), 0x56.toByte(), 0xBD.toByte(), 0x20.toByte(), 0xEA.toByte(), 0x6D.toByte(),
  )

  private val TERTIARY_DATA = byteArrayOf(
    0xED.toByte(), 0x1D.toByte(), 0xF9.toByte(), 0x80.toByte(), 0x10.toByte(), 0xB4.toByte(), 0x85.toByte(), 0x6B.toByte(),
    0x90.toByte(), 0xAA.toByte(), 0x34.toByte(), 0x68.toByte(), 0x5A.toByte(), 0x24.toByte(), 0x87.toByte(), 0xA9.toByte(),
    0xAF.toByte(), 0x27.toByte(), 0x3B.toByte(), 0x9F.toByte(), 0x30.toByte(), 0xA6.toByte(), 0x76.toByte(), 0xCB.toByte(),
    0x73.toByte(), 0x75.toByte(), 0xE9.toByte(), 0x6B.toByte(), 0x4D.toByte(), 0x4E.toByte(), 0xB2.toByte(), 0xA6.toByte(),
    0x63.toByte(), 0x5B.toByte(), 0xE3.toByte(), 0x99.toByte(), 0x6F.toByte(), 0xF5.toByte(), 0xCA.toByte(), 0xB7.toByte(),
    0xA5.toByte(), 0x1C.toByte(), 0x5D.toByte(), 0xEE.toByte(), 0xF2.toByte(), 0xD8.toByte(), 0xF7.toByte(), 0x24.toByte(),
    0x74.toByte(), 0xED.toByte(), 0x67.toByte(), 0x77.toByte(), 0xFF.toByte(), 0x65.toByte(), 0x1C.toByte(), 0x6F.toByte(),
    0xDB.toByte(), 0x77.toByte(), 0xCB.toByte(), 0x18.toByte(), 0x82.toByte(), 0x61.toByte(), 0xB0.toByte(), 0xE3.toByte(),
    0x1C.toByte(), 0x8C.toByte(), 0xE2.toByte(),
  )

  private val HASH_TERTIARY = byteArrayOf(
    0xBD.toByte(), 0x87.toByte(), 0xD5.toByte(), 0x8B.toByte(), 0x2E.toByte(), 0x9A.toByte(), 0x89.toByte(), 0x15.toByte(),
    0xA8.toByte(), 0x27.toByte(), 0x95.toByte(), 0xB5.toByte(), 0x2B.toByte(), 0x70.toByte(), 0x1B.toByte(), 0xD4.toByte(),
    0x28.toByte(), 0x29.toByte(), 0x1B.toByte(), 0x0B.toByte(), 0x64.toByte(), 0x89.toByte(), 0x13.toByte(), 0x70.toByte(),
    0xBC.toByte(), 0x79.toByte(), 0x65.toByte(), 0x5F.toByte(), 0x88.toByte(), 0x3F.toByte(), 0xFA.toByte(), 0x34.toByte(),
  )

  private val SEALED_SLOT_A = byteArrayOf(
    0x6C.toByte(), 0x47.toByte(), 0x30.toByte(), 0x80.toByte(), 0xA8.toByte(), 0x3A.toByte(), 0xA9.toByte(), 0xA2.toByte(),
    0x0E.toByte(), 0x56.toByte(), 0x84.toByte(), 0x0B.toByte(), 0x84.toByte(), 0xCA.toByte(), 0x53.toByte(), 0xB8.toByte(),
  )

  private val HASH_SEALED_A = byteArrayOf(
    0x4F.toByte(), 0x37.toByte(), 0xAB.toByte(), 0xE4.toByte(), 0x0B.toByte(), 0x26.toByte(), 0x31.toByte(), 0xD0.toByte(),
    0x70.toByte(), 0xF6.toByte(), 0xD1.toByte(), 0xA3.toByte(), 0xE5.toByte(), 0x73.toByte(), 0xAB.toByte(), 0x1F.toByte(),
    0x31.toByte(), 0x88.toByte(), 0x74.toByte(), 0xB9.toByte(), 0x93.toByte(), 0xAD.toByte(), 0xAA.toByte(), 0x26.toByte(),
    0x06.toByte(), 0xE7.toByte(), 0xA7.toByte(), 0x45.toByte(), 0xF1.toByte(), 0xCB.toByte(), 0x74.toByte(), 0x82.toByte(),
  )

  private val SEALED_VIP_SLOT_A = byteArrayOf(
    0x55.toByte(), 0x16.toByte(), 0x79.toByte(), 0x7C.toByte(), 0xED.toByte(), 0x54.toByte(), 0xB3.toByte(), 0x05.toByte(),
    0x33.toByte(), 0x8A.toByte(), 0xAE.toByte(), 0x91.toByte(), 0x34.toByte(), 0x03.toByte(), 0xD0.toByte(), 0xD5.toByte(),
    0x7E.toByte(), 0xBA.toByte(), 0xC4.toByte(), 0x1B.toByte(),
  )

  private val HASH_SEALED_VIP_A = byteArrayOf(
    0x3C.toByte(), 0xF1.toByte(), 0xED.toByte(), 0x9D.toByte(), 0x8B.toByte(), 0x30.toByte(), 0xDC.toByte(), 0x94.toByte(),
    0x8D.toByte(), 0xB1.toByte(), 0x28.toByte(), 0x63.toByte(), 0x69.toByte(), 0x27.toByte(), 0x22.toByte(), 0x83.toByte(),
    0x1B.toByte(), 0x14.toByte(), 0x5F.toByte(), 0xA5.toByte(), 0xEC.toByte(), 0xAF.toByte(), 0xA6.toByte(), 0xC8.toByte(),
    0x5F.toByte(), 0x48.toByte(), 0xE7.toByte(), 0xB7.toByte(), 0x10.toByte(), 0xFF.toByte(), 0xF1.toByte(), 0xD0.toByte(),
  )

  private val HASH_LUT = byteArrayOf(
    0x0F.toByte(), 0x3D.toByte(), 0x4F.toByte(), 0x97.toByte(), 0x05.toByte(), 0x65.toByte(), 0x83.toByte(), 0x7B.toByte(),
    0xAE.toByte(), 0x2C.toByte(), 0x89.toByte(), 0x53.toByte(), 0x22.toByte(), 0x3B.toByte(), 0x3C.toByte(), 0xEE.toByte(),
    0xEB.toByte(), 0xFA.toByte(), 0xF6.toByte(), 0x79.toByte(), 0x4C.toByte(), 0xF3.toByte(), 0x7E.toByte(), 0x19.toByte(),
    0xFE.toByte(), 0xDD.toByte(), 0x8B.toByte(), 0xD4.toByte(), 0x31.toByte(), 0xAB.toByte(), 0x1D.toByte(), 0x60.toByte(),
  )

  private val HASH_FIRESTORE_DB = byteArrayOf(
    0xAC.toByte(), 0xCB.toByte(), 0x5A.toByte(), 0xE3.toByte(), 0xFF.toByte(), 0x5C.toByte(), 0x67.toByte(), 0x28.toByte(),
    0xE8.toByte(), 0x0D.toByte(), 0xEF.toByte(), 0x39.toByte(), 0x94.toByte(), 0x87.toByte(), 0x42.toByte(), 0x45.toByte(),
    0x71.toByte(), 0x5E.toByte(), 0xAC.toByte(), 0x43.toByte(), 0x92.toByte(), 0xD7.toByte(), 0xF4.toByte(), 0x78.toByte(),
    0xF0.toByte(), 0x92.toByte(), 0x6D.toByte(), 0xFA.toByte(), 0x8D.toByte(), 0xF8.toByte(), 0x86.toByte(), 0x6E.toByte(),
  )

  private val HASH_ADMIN_EMAIL = byteArrayOf(
    0xBF.toByte(), 0x6E.toByte(), 0xAC.toByte(), 0xB6.toByte(), 0xAF.toByte(), 0xD0.toByte(), 0xCA.toByte(), 0x7A.toByte(),
    0xBF.toByte(), 0xBE.toByte(), 0x54.toByte(), 0xC5.toByte(), 0x48.toByte(), 0x33.toByte(), 0xDE.toByte(), 0x17.toByte(),
    0x65.toByte(), 0xB7.toByte(), 0x9B.toByte(), 0x61.toByte(), 0x4B.toByte(), 0x4F.toByte(), 0x3E.toByte(), 0x52.toByte(),
    0x08.toByte(), 0xE6.toByte(), 0xB6.toByte(), 0xCB.toByte(), 0xD6.toByte(), 0xB8.toByte(), 0x55.toByte(), 0x1D.toByte(),
  )

  private val HASH_GATEWAY_VP = byteArrayOf(
    0x5B.toByte(), 0x56.toByte(), 0xC8.toByte(), 0xA9.toByte(), 0x69.toByte(), 0xEE.toByte(), 0xA1.toByte(), 0x6D.toByte(),
    0x47.toByte(), 0x59.toByte(), 0x58.toByte(), 0x25.toByte(), 0xCF.toByte(), 0xD7.toByte(), 0x3B.toByte(), 0x92.toByte(),
    0x3B.toByte(), 0xCA.toByte(), 0xA7.toByte(), 0x1F.toByte(), 0xB5.toByte(), 0xBC.toByte(), 0xED.toByte(), 0x7F.toByte(),
    0x1E.toByte(), 0x26.toByte(), 0x34.toByte(), 0x5C.toByte(), 0x76.toByte(), 0x20.toByte(), 0x7A.toByte(), 0xB8.toByte(),
  )

  private val HASH_APP_EXCLUSIVE = byteArrayOf(
    0x4A.toByte(), 0xD8.toByte(), 0x27.toByte(), 0x45.toByte(), 0x85.toByte(), 0xD7.toByte(), 0x34.toByte(), 0x17.toByte(),
    0x31.toByte(), 0xBD.toByte(), 0x8E.toByte(), 0x8F.toByte(), 0x95.toByte(), 0x14.toByte(), 0x41.toByte(), 0xD8.toByte(),
    0x22.toByte(), 0xDD.toByte(), 0x9E.toByte(), 0xDF.toByte(), 0x18.toByte(), 0xC6.toByte(), 0x12.toByte(), 0xFC.toByte(),
    0xCB.toByte(), 0x92.toByte(), 0x47.toByte(), 0x9F.toByte(), 0x08.toByte(), 0x16.toByte(), 0xB3.toByte(), 0xE9.toByte(),
  )

  private const val PASSPORT_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789@#%*"

  private fun sha256(bytes: ByteArray): ByteArray {
    return MessageDigest.getInstance("SHA-256").digest(bytes)
  }

  private fun deriveTokenString(digest: ByteArray, length: Int): String {
    val sb = StringBuilder(length)
    for (i in 0 until length) {
      val b = digest[i % digest.size].toInt() and 0xFF
      val extra = digest[(i * 7 + 3) % digest.size].toInt() and 0xFF
      sb.append(PASSPORT_ALPHABET[(b + extra) % PASSPORT_ALPHABET.length])
    }
    return sb.toString()
  }

  internal fun deriveGatewayCredentialsFromSeed(
    seedBytes: ByteArray,
    firebaseProjectId: String,
    firestoreDbId: String,
    adminEmail: String,
  ): BuiltinGatewayCredentials {
    val seedHex = seedBytes.joinToString("") { "%02x".format(it) }
    val ctxTail = "${firebaseProjectId.trim()}|${firestoreDbId.trim()}|${adminEmail.trim().lowercase()}"
    val hmacDigest = sha256("ARIYAN_V5_GW_HMAC|$seedHex|$ctxTail".toByteArray(Charsets.UTF_8))
    val reqDigest = sha256("ARIYAN_V5_GW_REQ|$seedHex|$ctxTail".toByteArray(Charsets.UTF_8))
    val adminDigest = sha256("ARIYAN_V5_GW_ADMIN|$seedHex|$ctxTail".toByteArray(Charsets.UTF_8))
    val masterDigest = sha256("ARIYAN_V5_GW_MASTER|$seedHex|$ctxTail".toByteArray(Charsets.UTF_8))
    return BuiltinGatewayCredentials(
      hmacSecret = hmacDigest.joinToString("") { "%02x".format(it) },
      requestPass = deriveTokenString(reqDigest, 24),
      adminSecret = deriveTokenString(adminDigest, 26),
      masterKey = masterDigest.joinToString("") { "%02x".format(it) },
    )
  }

  fun resolveBuiltinGatewaySecrets(
    context: Context,
    firebaseProjectId: String,
    firestoreDbId: String,
    adminEmail: String,
  ): BuiltinGatewayCredentials? {
    val appCtx = context.applicationContext
    if (NativeShieldBridge.isRobolectricHost()) {
      // Deterministic Robolectric host seed (never used on real devices; devices always unseal .so slot 7)
      val hostSeed = sha256("ROBOLECTRIC_HOST_V5|${appCtx.packageName}|${appCtx.getString(com.example.R.string.app_name)}".toByteArray(Charsets.UTF_8))
      return deriveGatewayCredentialsFromSeed(hostSeed, firebaseProjectId, firestoreDbId, adminEmail)
    }
    if (!NativeShieldBridge.verifyNativeShield(appCtx)) return null
    return try {
      val appName = appCtx.getString(com.example.R.string.app_name)
      val pkgName = appCtx.packageName
      val lut = appCtx.assets.open(LUT_ASSET_NAME).use { it.readBytes() }
      val nativeSeed = NativeShieldBridge.unsealNativeSlot(appName, pkgName, lut, 7) ?: return null
      try {
        if (nativeSeed.size != 32 || !MessageDigest.isEqual(sha256(nativeSeed), HASH_GATEWAY_VP)) {
          return null
        }
        deriveGatewayCredentialsFromSeed(nativeSeed, firebaseProjectId, firestoreDbId, adminEmail)
      } finally {
        nativeSeed.fill(0)
      }
    } catch (_: Throwable) {
      null
    }
  }

  fun resolveAppExclusiveMasterKey(context: Context): ByteArray? {
    val appCtx = context.applicationContext
    val appName = try {
      appCtx.getString(com.example.R.string.app_name)
    } catch (_: Throwable) {
      appCtx.applicationInfo.loadLabel(appCtx.packageManager).toString()
    }
    val pkgName = appCtx.packageName
    if (NativeShieldBridge.isRobolectricHost()) {
      return sha256("ROBOLECTRIC_APP_EX_V5|$appName|$pkgName".toByteArray(Charsets.UTF_8))
    }
    if (!NativeShieldBridge.verifyNativeShield(appCtx)) return null
    return try {
      val lut = appCtx.assets.open(LUT_ASSET_NAME).use { it.readBytes() }
      if (lut.size != LUT_SIZE || !MessageDigest.isEqual(sha256(lut), HASH_LUT)) return null
      val key = NativeShieldBridge.unsealNativeSlot(appName, pkgName, lut, 9) ?: return null
      if (key.size != 32 || !MessageDigest.isEqual(sha256(key), HASH_APP_EXCLUSIVE)) {
        key.fill(0)
        return null
      }
      key
    } catch (_: Throwable) {
      null
    }
  }

  internal fun isAppNameDigestValid(candidate: String): Boolean {
    return MessageDigest.isEqual(sha256(candidate.toByteArray(Charsets.UTF_8)), HASH_APP_NAME)
  }

  internal fun isPackageDigestValid(candidate: String): Boolean {
    return MessageDigest.isEqual(sha256(candidate.toByteArray(Charsets.UTF_8)), HASH_PKG_NAME)
  }

  internal fun isFirestoreDbDigestValid(candidate: String): Boolean {
    return MessageDigest.isEqual(sha256(candidate.toByteArray(Charsets.UTF_8)), HASH_FIRESTORE_DB)
  }

  internal fun isAdminEmailDigestValid(candidate: String): Boolean {
    return MessageDigest.isEqual(sha256(candidate.toByteArray(Charsets.UTF_8)), HASH_ADMIN_EMAIL)
  }

  private fun deriveMasterKey(appName: String, packageName: String): ByteArray {
    val prefix = "$appName::$packageName::".toByteArray(Charsets.UTF_8)
    val input = ByteArray(prefix.size + SEED.size)
    System.arraycopy(prefix, 0, input, 0, prefix.size)
    System.arraycopy(SEED, 0, input, prefix.size, SEED.size)
    return sha256(input)
  }

  private fun deriveTransportAesKey(appName: String, packageName: String, lut: ByteArray): SecretKeySpec {
    val master = deriveMasterKey(appName, packageName)
    val md = MessageDigest.getInstance("SHA-256")
    md.update(master)
    md.update(lut)
    md.update("ARIYAN_V4_RUNTIME_TRANSPORT".toByteArray(Charsets.UTF_8))
    return SecretKeySpec(md.digest(), "AES")
  }

  private fun decodeSlotBytes(
    masterKey: ByteArray,
    lut: ByteArray,
    idx: Int,
    reversedEncoded: ByteArray,
  ): ByteArray {
    val subInput = ByteArray(masterKey.size + 2)
    System.arraycopy(masterKey, 0, subInput, 0, masterKey.size)
    subInput[masterKey.size] = (idx and 0xFF).toByte()
    subInput[masterKey.size + 1] = ((idx * 31 + 7) and 0xFF).toByte()
    val subKey = sha256(subInput)

    val n = reversedEncoded.size
    val out = ByteArray(n)
    for (i in 0 until n) {
      val v = reversedEncoded[n - 1 - i].toInt() and 0xFF
      val shift = (i * 19 + idx * 11) and 0xFF
      val x = (v - shift) and 0xFF
      val keyByte = subKey[i % subKey.size].toInt() and 0xFF
      val lutIdx = (((masterKey[(idx * 7 + i * 3) % masterKey.size].toInt() and 0xFF) * 17) + (i * 131) + (idx * 59)) and 0xFFF
      val lutByte = lut[lutIdx].toInt() and 0xFF
      out[i] = (x xor keyByte xor lutByte).toByte()
    }
    return out
  }

  internal fun resolveVerifiedBundleWithLut(
    appName: String,
    packageName: String,
    lut: ByteArray,
  ): VerifiedRuntimeBundle? {
    if (
      lut.size != LUT_SIZE ||
      !MessageDigest.isEqual(sha256(lut), HASH_LUT) ||
      !isAppNameDigestValid(appName) ||
      !isPackageDigestValid(packageName)
    ) {
      return null
    }
    return try {
      val masterKey = deriveMasterKey(appName, packageName)
      val e0Bytes = decodeSlotBytes(masterKey, lut, 0, PRIMARY_DATA)
      val e1Bytes = decodeSlotBytes(masterKey, lut, 1, SECONDARY_DATA)
      val e2Bytes = decodeSlotBytes(masterKey, lut, 2, TERTIARY_DATA)
      val sealedA = decodeSlotBytes(masterKey, lut, 3, SEALED_SLOT_A)
      val sealedVipA = decodeSlotBytes(masterKey, lut, 5, SEALED_VIP_SLOT_A)

      if (!MessageDigest.isEqual(sha256(e0Bytes), HASH_PRIMARY)) return null
      if (!MessageDigest.isEqual(sha256(e1Bytes), HASH_SECONDARY)) return null
      if (!MessageDigest.isEqual(sha256(e2Bytes), HASH_TERTIARY)) return null
      if (!MessageDigest.isEqual(sha256(sealedA), HASH_SEALED_A)) return null
      if (!MessageDigest.isEqual(sha256(sealedVipA), HASH_SEALED_VIP_A)) return null

      val e0 = String(e0Bytes, Charsets.UTF_8)
      val e1 = String(e1Bytes, Charsets.UTF_8)
      val e2 = String(e2Bytes, Charsets.UTF_8)
      val combined = "$e0|$e1|$e2".toByteArray(Charsets.UTF_8)
      if (!MessageDigest.isEqual(sha256(combined), HASH_COMBINED)) return null

      VerifiedRuntimeBundle(
        endpoints = arrayOf(e0, e1, e2),
        sealedName = sealedA,
        sealedVipName = sealedVipA,
      )
    } catch (_: Throwable) {
      null
    }
  }

  internal fun sealArchiveSecretWithLut(
    appName: String,
    packageName: String,
    lut: ByteArray,
    slotId: String,
    kind: String,
    vaultVersion: Long,
    plaintextSecret: String,
  ): String? {
    if (
      lut.size != LUT_SIZE ||
      !MessageDigest.isEqual(sha256(lut), HASH_LUT) ||
      !isAppNameDigestValid(appName) ||
      !isPackageDigestValid(packageName) ||
      plaintextSecret.isEmpty()
    ) {
      return null
    }
    return try {
      val key = deriveTransportAesKey(appName, packageName, lut)
      val iv = ByteArray(GCM_IV_LEN)
      secureRandom.nextBytes(iv)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD("$slotId|$kind|$vaultVersion".toByteArray(Charsets.UTF_8))
      val ciphertext = cipher.doFinal(plaintextSecret.toByteArray(Charsets.UTF_8))
      val packed = ByteArray(iv.size + ciphertext.size)
      System.arraycopy(iv, 0, packed, 0, iv.size)
      System.arraycopy(ciphertext, 0, packed, iv.size, ciphertext.size)
      Base64.encodeToString(packed, Base64.NO_WRAP)
    } catch (_: Throwable) {
      null
    }
  }

  internal fun unsealArchiveSecretWithLut(
    appName: String,
    packageName: String,
    lut: ByteArray,
    slotId: String,
    kind: String,
    vaultVersion: Long,
    encryptedBlobB64: String,
  ): String? {
    if (
      lut.size != LUT_SIZE ||
      !MessageDigest.isEqual(sha256(lut), HASH_LUT) ||
      !isAppNameDigestValid(appName) ||
      !isPackageDigestValid(packageName) ||
      encryptedBlobB64.isBlank()
    ) {
      return null
    }
    return try {
      val packed = Base64.decode(encryptedBlobB64, Base64.NO_WRAP)
      if (packed.size <= GCM_IV_LEN + 16) return null
      val iv = packed.copyOfRange(0, GCM_IV_LEN)
      val ciphertext = packed.copyOfRange(GCM_IV_LEN, packed.size)
      val key = deriveTransportAesKey(appName, packageName, lut)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD("$slotId|$kind|$vaultVersion".toByteArray(Charsets.UTF_8))
      val plain = cipher.doFinal(ciphertext)
      val secret = String(plain, Charsets.UTF_8)
      plain.fill(0)
      secret.takeIf { it.isNotEmpty() }
    } catch (_: Throwable) {
      null
    }
  }

  fun sealArchiveSecretForServer(
    context: Context,
    slotId: String,
    kind: String,
    vaultVersion: Long,
    plaintextSecret: String,
  ): String? {
    return try {
      val appCtx = context.applicationContext
      val appName = appCtx.applicationInfo.loadLabel(appCtx.packageManager).toString()
      val lut = appCtx.assets.open(LUT_ASSET_NAME).use { it.readBytes() }
      sealArchiveSecretWithLut(appName, appCtx.packageName, lut, slotId, kind, vaultVersion, plaintextSecret)
    } catch (_: Throwable) {
      null
    }
  }

  fun unsealArchiveSecretFromServer(
    context: Context,
    slotId: String,
    kind: String,
    vaultVersion: Long,
    encryptedBlobB64: String,
  ): String? {
    return try {
      val appCtx = context.applicationContext
      val appName = appCtx.applicationInfo.loadLabel(appCtx.packageManager).toString()
      val lut = appCtx.assets.open(LUT_ASSET_NAME).use { it.readBytes() }
      unsealArchiveSecretWithLut(appName, appCtx.packageName, lut, slotId, kind, vaultVersion, encryptedBlobB64)
    } catch (_: Throwable) {
      null
    }
  }

  fun resolveVerifiedBundle(
    context: Context,
    appName: String,
    packageName: String,
  ): VerifiedRuntimeBundle? {
    return try {
      val lut = context.applicationContext.assets.open(LUT_ASSET_NAME).use { it.readBytes() }
      if (!NativeShieldBridge.isRobolectricHost()) {
        val nativeEndpoints = NativeShieldBridge.unsealNativeEndpoints(appName, packageName, lut) ?: return null
        val nativeSealedA = NativeShieldBridge.unsealNativeSlot(appName, packageName, lut, 3) ?: return null
        val nativeSealedVipA = NativeShieldBridge.unsealNativeSlot(appName, packageName, lut, 5) ?: return null
        if (
          nativeEndpoints.size != 3 ||
          nativeSealedA.isEmpty() ||
          nativeSealedVipA.isEmpty() ||
          !MessageDigest.isEqual(sha256(nativeSealedA), HASH_SEALED_A) ||
          !MessageDigest.isEqual(sha256(nativeSealedVipA), HASH_SEALED_VIP_A)
        ) {
          return null
        }
        return VerifiedRuntimeBundle(
          endpoints = nativeEndpoints,
          sealedName = nativeSealedA,
          sealedVipName = nativeSealedVipA,
        )
      }
      resolveVerifiedBundleWithLut(appName, packageName, lut)
    } catch (_: Throwable) {
      null
    }
  }
}
