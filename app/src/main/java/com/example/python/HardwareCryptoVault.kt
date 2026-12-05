package com.example.python

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object HardwareCryptoVault {
  private const val ANDROID_KEYSTORE = "AndroidKeyStore"
  private const val KEY_ALIAS = "ariyan_a9x_hw_vault_v5"
  private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
  private const val GCM_TAG_BITS = 128
  private const val MAGIC = 0x41395856 // "A9XV"
  private const val VAULT_FORMAT_VERSION = 1

  @Volatile
  private var robolectricTestKey: SecretKey? = null

  private fun isRobolectricHost(): Boolean {
    return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
  }

  private fun vaultDir(context: Context): File {
    val dir = File(context.applicationContext.noBackupFilesDir, ".a9/.k")
    if (!dir.exists()) {
      dir.mkdirs()
    }
    try {
      dir.setReadable(true, true)
      dir.setWritable(true, true)
      dir.setExecutable(true, true)
    } catch (_: Throwable) {
    }
    return dir
  }

  @Synchronized
  private fun getOrCreateKey(): SecretKey {
    try {
      val ks = KeyStore.getInstance(ANDROID_KEYSTORE)
      ks.load(null)
      val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
      if (existing != null) return existing

      val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
      val spec = KeyGenParameterSpec.Builder(
        KEY_ALIAS,
        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
      )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .setRandomizedEncryptionRequired(true)
        .build()
      keyGen.init(spec)
      return keyGen.generateKey()
    } catch (t: Throwable) {
      if (isRobolectricHost()) {
        val cached = robolectricTestKey
        if (cached != null) return cached
        val gen = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val wrapped = SecretKeySpec(gen.encoded, "AES")
        robolectricTestKey = wrapped
        return wrapped
      }
      throw SecurityException("Hardware vault key unavailable", t)
    }
  }

  fun writeSealedBytes(
    context: Context,
    slotFileName: String,
    aadString: String,
    plainBytes: ByteArray,
  ): Boolean {
    return try {
      val key = getOrCreateKey()
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, key)
      cipher.updateAAD(aadString.toByteArray(Charsets.UTF_8))
      val iv = cipher.iv
      val ciphertext = cipher.doFinal(plainBytes)

      val baos = ByteArrayOutputStream(16 + iv.size + ciphertext.size)
      DataOutputStream(baos).use { dos ->
        dos.writeInt(MAGIC)
        dos.writeInt(VAULT_FORMAT_VERSION)
        dos.writeInt(iv.size)
        dos.write(iv)
        dos.writeInt(ciphertext.size)
        dos.write(ciphertext)
      }

      val target = File(vaultDir(context), slotFileName)
      val tmp = File(vaultDir(context), "$slotFileName.tmp")
      tmp.writeBytes(baos.toByteArray())
      try {
        tmp.setReadable(true, true)
        tmp.setWritable(true, true)
      } catch (_: Throwable) {
      }
      if (!tmp.renameTo(target)) {
        target.writeBytes(baos.toByteArray())
        tmp.delete()
      }
      try {
        target.setReadable(true, true)
        target.setWritable(true, true)
      } catch (_: Throwable) {
      }
      true
    } catch (_: Throwable) {
      false
    }
  }

  fun readSealedBytes(
    context: Context,
    slotFileName: String,
    aadString: String,
  ): ByteArray? {
    val target = File(vaultDir(context), slotFileName)
    if (!target.isFile) return null
    return try {
      val raw = target.readBytes()
      if (raw.size < 20 || raw.size > 65536) return null
      val dis = DataInputStream(ByteArrayInputStream(raw))
      val magic = dis.readInt()
      val ver = dis.readInt()
      if (magic != MAGIC || ver != VAULT_FORMAT_VERSION) return null
      val ivLen = dis.readInt()
      if (ivLen !in 12..32) return null
      val iv = ByteArray(ivLen)
      dis.readFully(iv)
      val ctLen = dis.readInt()
      if (ctLen < 16 || ctLen > 65536) return null
      val ciphertext = ByteArray(ctLen)
      dis.readFully(ciphertext)

      val key = getOrCreateKey()
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD(aadString.toByteArray(Charsets.UTF_8))
      cipher.doFinal(ciphertext)
    } catch (_: Throwable) {
      null
    }
  }

  fun deleteSlot(context: Context, slotFileName: String) {
    try {
      val target = File(vaultDir(context), slotFileName)
      if (target.isFile) {
        val len = target.length().toInt().coerceIn(0, 65536)
        if (len > 0) {
          target.writeBytes(ByteArray(len))
        }
        target.delete()
      }
      val tmp = File(vaultDir(context), "$slotFileName.tmp")
      if (tmp.exists()) tmp.delete()
    } catch (_: Throwable) {
    }
  }
}
