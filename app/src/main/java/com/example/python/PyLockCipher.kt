package com.example.python

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class ArLockDecrypted(
  val originalFileName: String,
  val rawBytes: ByteArray,
)

/**
 * Triple cipher engine:
 * 1. `PYLOCK01`: self-extracting PBKDF2-HMAC-SHA256 + zlib + HMAC-SHA256 counter-mode cipher for `.py` scripts.
 * 2. `ARLOCK01`: authenticated AES-256-GCM + zlib + 200k PBKDF2-HMAC-SHA256 universal container for any file type.
 * 3. `ARAPP501`: passwordless app-exclusive AES-256-GCM + native `.so` slot-9 bound container & Termux-blocking `.py` stub.
 */
object PyLockCipher {
  const val MAGIC_TEXT = "PYLOCK01"
  const val ARLOCK_MAGIC_TEXT = "ARLOCK01"
  const val ARAPP_MAGIC_TEXT = "ARAPP501"
  private val MAGIC_BYTES = MAGIC_TEXT.toByteArray(Charsets.US_ASCII)
  private val ARLOCK_MAGIC_BYTES = ARLOCK_MAGIC_TEXT.toByteArray(Charsets.US_ASCII)
  private val ARAPP_MAGIC_BYTES = ARAPP_MAGIC_TEXT.toByteArray(Charsets.US_ASCII)
  const val PBKDF2_ITERATIONS = 200_000
  const val SALT_SIZE = 16
  private const val GCM_IV_LEN = 12
  private const val GCM_TAG_BITS = 128

  private val SALT_REGEX = Regex("""SALT\s*=\s*bytes\.fromhex\(\s*["']([0-9a-fA-F]+)["']\s*\)""")
  private val ENC_REGEX = Regex("""ENCRYPTED\s*=\s*base64\.b64decode\(\s*(?:\"\"\"|'''|\"|')([A-Za-z0-9+/=\s]+)(?:\"\"\"|'''|\"|')\s*\)""")
  private val ITER_REGEX = Regex("""ITERATIONS\s*=\s*(\d+)""")
  private val ARAPP_PAYLOAD_REGEX = Regex("""ARAPP501_PAYLOAD\s*=\s*(?:\"\"\"|'''|\"|')([A-Za-z0-9+/=\s]+)(?:\"\"\"|'''|\"|')""")

  private val random = SecureRandom()

  fun deriveKey(
    password: String,
    salt: ByteArray,
    iterations: Int = PBKDF2_ITERATIONS,
  ): ByteArray {
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
    return try {
      factory.generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
    }
  }

  fun keystream(key: ByteArray, length: Int): ByteArray {
    if (length <= 0) return ByteArray(0)
    val out = ByteArray(length)
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(key, "HmacSHA256"))
    val counterBuf = ByteArray(8)
    var offset = 0
    var counter = 0L
    while (offset < length) {
      for (i in 7 downTo 0) {
        counterBuf[i] = ((counter ushr ((7 - i) * 8)) and 0xFF).toByte()
      }
      val block = mac.doFinal(counterBuf)
      val toCopy = minOf(block.size, length - offset)
      System.arraycopy(block, 0, out, offset, toCopy)
      offset += toCopy
      counter++
    }
    return out
  }

  fun compressZlibLevel9(input: ByteArray): ByteArray {
    val deflater = Deflater(Deflater.BEST_COMPRESSION)
    deflater.setInput(input)
    deflater.finish()
    val out = ByteArrayOutputStream(maxOf(64, input.size / 2))
    val buf = ByteArray(4096)
    try {
      while (!deflater.finished()) {
        val count = deflater.deflate(buf)
        if (count <= 0) break
        out.write(buf, 0, count)
      }
    } finally {
      deflater.end()
    }
    return out.toByteArray()
  }

  fun decompressZlib(input: ByteArray): ByteArray {
    val inflater = Inflater()
    inflater.setInput(input)
    val out = ByteArrayOutputStream(maxOf(128, input.size * 2))
    val buf = ByteArray(4096)
    try {
      while (!inflater.finished()) {
        val count = inflater.inflate(buf)
        if (count == 0) {
          if (inflater.needsInput() || inflater.needsDictionary()) {
            throw IllegalStateException("Incomplete zlib stream")
          }
          break
        }
        out.write(buf, 0, count)
      }
    } finally {
      inflater.end()
    }
    return out.toByteArray()
  }

  fun encryptToLoaderScript(
    sourceText: String,
    password: String,
    iterations: Int = PBKDF2_ITERATIONS,
  ): String {
    require(sourceText.isNotEmpty()) { "Python script cannot be empty." }
    require(password.length >= 4) { "Password must be at least 4 characters." }
    require(iterations in 1_000..1_000_000) { "Invalid PBKDF2 iteration count." }

    val sourceBytes = sourceText.toByteArray(Charsets.UTF_8)
    val compressed = compressZlibLevel9(sourceBytes)
    val payload = ByteArray(MAGIC_BYTES.size + compressed.size)
    System.arraycopy(MAGIC_BYTES, 0, payload, 0, MAGIC_BYTES.size)
    System.arraycopy(compressed, 0, payload, MAGIC_BYTES.size, compressed.size)

    val salt = ByteArray(SALT_SIZE)
    random.nextBytes(salt)

    val key = deriveKey(password, salt, iterations)
    val ks = keystream(key, payload.size)
    val encrypted = ByteArray(payload.size)
    for (i in payload.indices) {
      encrypted[i] = (payload[i].toInt() xor ks[i].toInt()).toByte()
    }
    key.fill(0)
    ks.fill(0)
    payload.fill(0)

    val saltHex = salt.joinToString("") { "%02x".format(it) }
    val b64 = Base64.getEncoder().encodeToString(encrypted)

    return buildString(b64.length + 1400) {
      append("# -*- coding: utf-8 -*-\n")
      append("# ARIYAN GLORY PRO — Protected Python Runtime Script (PYLOCK01)\n")
      append("import base64\n")
      append("import getpass\n")
      append("import hashlib\n")
      append("import hmac\n")
      append("import sys\n")
      append("import zlib\n\n")
      append("MAGIC = b'").append(MAGIC_TEXT).append("'\n")
      append("SALT = bytes.fromhex(\"").append(saltHex).append("\")\n")
      append("ENCRYPTED = base64.b64decode('").append(b64).append("')\n")
      append("ITERATIONS = ").append(iterations).append('\n')
      append('\n')
      append("def _derive_key(password: str, salt: bytes) -> bytes:\n")
      append("    return hashlib.pbkdf2_hmac('sha256', password.encode('utf-8'), salt, ITERATIONS, dklen=32)\n")
      append('\n')
      append("def _xor_bytes(data: bytes, key: bytes) -> bytes:\n")
      append("    blocks = []\n")
      append("    total = len(data)\n")
      append("    counter = 0\n")
      append("    while len(blocks) * 32 < total:\n")
      append("        blocks.append(hmac.new(key, counter.to_bytes(8, 'big'), hashlib.sha256).digest())\n")
      append("        counter += 1\n")
      append("    ks = b''.join(blocks)[:total]\n")
      append("    return bytes(a ^ b for a, b in zip(data, ks))\n")
      append('\n')
      append("def _unlock(pwd: str) -> bytes:\n")
      append("    key = _derive_key(pwd, SALT)\n")
      append("    dec = _xor_bytes(ENCRYPTED, key)\n")
      append("    if not dec.startswith(MAGIC):\n")
      append("        raise ValueError('Wrong password!')\n")
      append("    return zlib.decompress(dec[len(MAGIC):])\n")
      append('\n')
      append("def _run():\n")
      append("    for _ in range(3):\n")
      append("        try:\n")
      append("            pwd = getpass.getpass('Password: ')\n")
      append("        except Exception:\n")
      append("            pwd = input('Password: ')\n")
      append("        try:\n")
      append("            raw = _unlock(pwd)\n")
      append("            code = compile(raw.decode('utf-8'), __file__, 'exec')\n")
      append("            exec(code, {'__name__': '__main__', '__file__': __file__})\n")
      append("            return\n")
      append("        except Exception:\n")
      append("            print('Wrong password!')\n")
      append("    sys.exit(1)\n")
      append('\n')
      append("if __name__ == '__main__':\n")
      append("    _run()\n")
    }
  }

  fun isPyLockScript(text: String): Boolean {
    return text.contains(MAGIC_TEXT) &&
      SALT_REGEX.containsMatchIn(text) &&
      ENC_REGEX.containsMatchIn(text)
  }

  fun tryUnlockLoader(loaderText: String, password: String): String? {
    val saltMatch = SALT_REGEX.find(loaderText) ?: return null
    val encMatch = ENC_REGEX.find(loaderText) ?: return null
    val iterMatch = ITER_REGEX.find(loaderText)
    val saltHex = saltMatch.groupValues[1]
    if (saltHex.length % 2 != 0 || saltHex.isEmpty()) return null
    val salt = ByteArray(saltHex.length / 2) { idx ->
      saltHex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
    }
    val b64Clean = encMatch.groupValues[1].replace(Regex("\\s+"), "")
    val encrypted = try {
      Base64.getDecoder().decode(b64Clean)
    } catch (_: IllegalArgumentException) {
      return null
    }
    val iterations = (iterMatch?.groupValues?.get(1)?.toIntOrNull() ?: PBKDF2_ITERATIONS)
      .coerceIn(1_000, 1_000_000)

    val key = deriveKey(password, salt, iterations)
    val ks = keystream(key, encrypted.size)
    val decrypted = ByteArray(encrypted.size)
    for (i in encrypted.indices) {
      decrypted[i] = (encrypted[i].toInt() xor ks[i].toInt()).toByte()
    }
    key.fill(0)
    ks.fill(0)

    if (decrypted.size < MAGIC_BYTES.size) return null
    for (i in MAGIC_BYTES.indices) {
      if (decrypted[i] != MAGIC_BYTES[i]) return null
    }
    val compressed = decrypted.copyOfRange(MAGIC_BYTES.size, decrypted.size)
    return try {
      String(decompressZlib(compressed), Charsets.UTF_8)
    } catch (_: Throwable) {
      null
    }
  }

  fun isArLockBytes(rawBytes: ByteArray): Boolean {
    if (rawBytes.size < ARLOCK_MAGIC_BYTES.size + SALT_SIZE + 4 + GCM_IV_LEN + 2 + 16) return false
    for (i in ARLOCK_MAGIC_BYTES.indices) {
      if (rawBytes[i] != ARLOCK_MAGIC_BYTES[i]) return false
    }
    return true
  }

  fun encryptAnyFileBytes(
    rawBytes: ByteArray,
    originalFileName: String,
    password: String,
    iterations: Int = PBKDF2_ITERATIONS,
  ): ByteArray {
    require(rawBytes.isNotEmpty()) { "Selected file cannot be empty." }
    require(password.length >= 4) { "Password must be at least 4 characters." }
    require(iterations in 1_000..1_000_000) { "Invalid PBKDF2 iteration count." }

    val cleanName = originalFileName.trim().take(120).ifBlank { "locked_file.bin" }
    val nameBytes = cleanName.toByteArray(Charsets.UTF_8)
    require(nameBytes.size <= 240) { "File name is too long." }

    val compressed = compressZlibLevel9(rawBytes)
    val salt = ByteArray(SALT_SIZE)
    val iv = ByteArray(GCM_IV_LEN)
    random.nextBytes(salt)
    random.nextBytes(iv)

    val key = deriveKey(password, salt, iterations)
    return try {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD("$ARLOCK_MAGIC_TEXT|$iterations|$cleanName".toByteArray(Charsets.UTF_8))
      val ciphertext = cipher.doFinal(compressed)

      val headerSize = ARLOCK_MAGIC_BYTES.size + SALT_SIZE + 4 + GCM_IV_LEN + 2 + nameBytes.size
      val out = ByteBuffer.allocate(headerSize + ciphertext.size)
      out.put(ARLOCK_MAGIC_BYTES)
      out.put(salt)
      out.putInt(iterations)
      out.put(iv)
      out.putShort(nameBytes.size.toShort())
      out.put(nameBytes)
      out.put(ciphertext)
      out.array()
    } finally {
      key.fill(0)
    }
  }

  fun tryUnlockAnyFileBytes(
    lockedBytes: ByteArray,
    password: String,
  ): ArLockDecrypted? {
    if (!isArLockBytes(lockedBytes) || password.isEmpty()) return null
    return try {
      val buf = ByteBuffer.wrap(lockedBytes)
      val magic = ByteArray(ARLOCK_MAGIC_BYTES.size)
      buf.get(magic)
      if (!magic.contentEquals(ARLOCK_MAGIC_BYTES)) return null

      val salt = ByteArray(SALT_SIZE)
      buf.get(salt)
      val iterations = buf.int
      if (iterations !in 1_000..2_000_000) return null

      val iv = ByteArray(GCM_IV_LEN)
      buf.get(iv)

      val nameLen = buf.short.toInt() and 0xFFFF
      if (nameLen > 240 || buf.remaining() <= nameLen + 16) return null
      val nameBytes = ByteArray(nameLen)
      buf.get(nameBytes)
      val origName = String(nameBytes, Charsets.UTF_8)

      val ciphertext = ByteArray(buf.remaining())
      buf.get(ciphertext)

      val key = deriveKey(password, salt, iterations)
      try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD("$ARLOCK_MAGIC_TEXT|$iterations|$origName".toByteArray(Charsets.UTF_8))
        val compressed = cipher.doFinal(ciphertext)
        val raw = decompressZlib(compressed)
        ArLockDecrypted(
          originalFileName = origName.ifBlank { "unlocked_file.bin" },
          rawBytes = raw,
        )
      } finally {
        key.fill(0)
      }
    } catch (_: Throwable) {
      null
    }
  }

  private fun deriveArAppFileKey(masterKey32: ByteArray, salt: ByteArray): ByteArray {
    require(masterKey32.size == 32) { "Invalid app-exclusive master key length." }
    require(salt.size == SALT_SIZE) { "Invalid salt length." }
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(masterKey32, "HmacSHA256"))
    mac.update("ARAPP501_FILE_V1|".toByteArray(Charsets.US_ASCII))
    return mac.doFinal(salt)
  }

  fun isArAppBytes(rawBytes: ByteArray): Boolean {
    if (rawBytes.size < ARAPP_MAGIC_BYTES.size + SALT_SIZE + GCM_IV_LEN + 2 + 16) return false
    for (i in ARAPP_MAGIC_BYTES.indices) {
      if (rawBytes[i] != ARAPP_MAGIC_BYTES[i]) return false
    }
    return true
  }

  fun isArAppScript(text: String): Boolean {
    return text.contains(ARAPP_MAGIC_TEXT) && ARAPP_PAYLOAD_REGEX.containsMatchIn(text)
  }

  fun encryptAppExclusiveBytes(
    rawBytes: ByteArray,
    originalFileName: String,
    masterKey32: ByteArray,
  ): ByteArray {
    require(rawBytes.isNotEmpty()) { "Selected file cannot be empty." }
    require(masterKey32.size == 32) { "App-exclusive native shield key unavailable." }

    val cleanName = originalFileName.trim().take(120).ifBlank { "locked_file.bin" }
    val nameBytes = cleanName.toByteArray(Charsets.UTF_8)
    require(nameBytes.size <= 240) { "File name is too long." }

    val compressed = compressZlibLevel9(rawBytes)
    val salt = ByteArray(SALT_SIZE)
    val iv = ByteArray(GCM_IV_LEN)
    random.nextBytes(salt)
    random.nextBytes(iv)

    val fileKey = deriveArAppFileKey(masterKey32, salt)
    return try {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(fileKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD("$ARAPP_MAGIC_TEXT|$cleanName".toByteArray(Charsets.UTF_8))
      val ciphertext = cipher.doFinal(compressed)

      val headerSize = ARAPP_MAGIC_BYTES.size + SALT_SIZE + GCM_IV_LEN + 2 + nameBytes.size
      val out = ByteBuffer.allocate(headerSize + ciphertext.size)
      out.put(ARAPP_MAGIC_BYTES)
      out.put(salt)
      out.put(iv)
      out.putShort(nameBytes.size.toShort())
      out.put(nameBytes)
      out.put(ciphertext)
      out.array()
    } finally {
      fileKey.fill(0)
    }
  }

  fun tryUnlockAppExclusiveBytes(
    lockedBytes: ByteArray,
    masterKey32: ByteArray,
  ): ArLockDecrypted? {
    if (!isArAppBytes(lockedBytes) || masterKey32.size != 32) return null
    return try {
      val buf = ByteBuffer.wrap(lockedBytes)
      val magic = ByteArray(ARAPP_MAGIC_BYTES.size)
      buf.get(magic)
      if (!magic.contentEquals(ARAPP_MAGIC_BYTES)) return null

      val salt = ByteArray(SALT_SIZE)
      buf.get(salt)

      val iv = ByteArray(GCM_IV_LEN)
      buf.get(iv)

      val nameLen = buf.short.toInt() and 0xFFFF
      if (nameLen > 240 || buf.remaining() <= nameLen + 16) return null
      val nameBytes = ByteArray(nameLen)
      buf.get(nameBytes)
      val origName = String(nameBytes, Charsets.UTF_8)

      val ciphertext = ByteArray(buf.remaining())
      buf.get(ciphertext)

      val fileKey = deriveArAppFileKey(masterKey32, salt)
      try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(fileKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD("$ARAPP_MAGIC_TEXT|$origName".toByteArray(Charsets.UTF_8))
        val compressed = cipher.doFinal(ciphertext)
        val raw = decompressZlib(compressed)
        ArLockDecrypted(
          originalFileName = origName.ifBlank { "unlocked_file.bin" },
          rawBytes = raw,
        )
      } finally {
        fileKey.fill(0)
      }
    } catch (_: Throwable) {
      null
    }
  }

  fun encryptToAppExclusivePyScript(
    sourceText: String,
    originalFileName: String,
    masterKey32: ByteArray,
  ): String {
    require(sourceText.isNotEmpty()) { "Python script cannot be empty." }
    require(masterKey32.size == 32) { "App-exclusive native shield key unavailable." }
    val cleanName = originalFileName.trim().take(120).ifBlank { "main.py" }
    val sealedContainer = encryptAppExclusiveBytes(
      rawBytes = sourceText.toByteArray(Charsets.UTF_8),
      originalFileName = cleanName,
      masterKey32 = masterKey32,
    )
    val b64 = Base64.getEncoder().encodeToString(sealedContainer)
    return buildString(b64.length + 420) {
      append("# -*- coding: utf-8 -*-\n")
      append("# ARIYAN GLORY PRO — App-Exclusive Protected Python Script (ARAPP501)\n")
      append("# Runs strictly inside ARIYAN GLORY PRO RAM. External/Termux execution blocked.\n")
      append("import sys\n\n")
      append("ARAPP501_PAYLOAD = \"\"\"").append(b64).append("\"\"\"\n\n")
      append("if __name__ == \"__main__\":\n")
      append("    sys.stderr.write(\"[!] Access Denied: Runs strictly inside ARIYAN GLORY PRO RAM. External/Termux execution blocked.\\n\")\n")
      append("    sys.exit(1)\n")
    }
  }

  fun tryUnlockAppExclusivePyScript(
    scriptText: String,
    masterKey32: ByteArray,
  ): ArLockDecrypted? {
    if (!isArAppScript(scriptText) || masterKey32.size != 32) return null
    val match = ARAPP_PAYLOAD_REGEX.find(scriptText) ?: return null
    val cleanB64 = match.groupValues[1].replace(Regex("\\s+"), "")
    val blob = try {
      Base64.getDecoder().decode(cleanB64)
    } catch (_: IllegalArgumentException) {
      return null
    }
    return tryUnlockAppExclusiveBytes(blob, masterKey32)
  }

  // --- Proprietary .a9xbd zero-magic stealth container (bound to native slot-9 key) ---
  private const val A9XBD_TAG_SIZE = 8
  private const val A9XBD_MIN_LEN = A9XBD_TAG_SIZE + SALT_SIZE + GCM_IV_LEN + 16 + 1

  private fun hmacSha256(key: ByteArray, label: ByteArray, data: ByteArray): ByteArray {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(key, "HmacSHA256"))
    mac.update(label)
    return mac.doFinal(data)
  }

  private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
    if (a.size != b.size) return false
    var diff = 0
    for (i in a.indices) {
      diff = diff or (a[i].toInt() xor b[i].toInt())
    }
    return diff == 0
  }

  fun isA9xbdBytes(rawBytes: ByteArray, masterKey32: ByteArray): Boolean {
    if (rawBytes.size < A9XBD_MIN_LEN || masterKey32.size != 32) return false
    return try {
      val actualTag = rawBytes.copyOfRange(0, A9XBD_TAG_SIZE)
      val salt = rawBytes.copyOfRange(A9XBD_TAG_SIZE, A9XBD_TAG_SIZE + SALT_SIZE)
      val expectedFull = hmacSha256(
        key = masterKey32,
        label = "A9XBD_HDR_V5|".toByteArray(Charsets.US_ASCII),
        data = salt,
      )
      val expectedTag = expectedFull.copyOfRange(0, A9XBD_TAG_SIZE)
      constantTimeEquals(actualTag, expectedTag)
    } catch (_: Throwable) {
      false
    }
  }

  fun encryptA9xbdBytes(
    rawBytes: ByteArray,
    originalFileName: String,
    masterKey32: ByteArray,
  ): ByteArray {
    require(rawBytes.isNotEmpty()) { "Selected file cannot be empty." }
    require(masterKey32.size == 32) { "Native shield key unavailable." }

    val cleanName = originalFileName.trim().take(120).ifBlank { "locked_file.bin" }
    val nameBytes = cleanName.toByteArray(Charsets.UTF_8)
    require(nameBytes.size <= 240) { "File name is too long." }

    val envelope = ByteBuffer.allocate(2 + nameBytes.size + rawBytes.size)
    envelope.putShort(nameBytes.size.toShort())
    envelope.put(nameBytes)
    envelope.put(rawBytes)
    val compressed = compressZlibLevel9(envelope.array())

    val salt = ByteArray(SALT_SIZE)
    val iv = ByteArray(GCM_IV_LEN)
    random.nextBytes(salt)
    random.nextBytes(iv)

    val maskedTag = hmacSha256(
      key = masterKey32,
      label = "A9XBD_HDR_V5|".toByteArray(Charsets.US_ASCII),
      data = salt,
    ).copyOfRange(0, A9XBD_TAG_SIZE)
    val aesKey = hmacSha256(
      key = masterKey32,
      label = "A9XBD_AES_V5|".toByteArray(Charsets.US_ASCII),
      data = salt,
    )
    val whKey = hmacSha256(
      key = masterKey32,
      label = "A9XBD_WH_V5|".toByteArray(Charsets.US_ASCII),
      data = iv,
    )
    val aadLabel = "A9XBD_V5".toByteArray(Charsets.US_ASCII)
    val aad = ByteArray(salt.size + maskedTag.size + aadLabel.size)
    System.arraycopy(salt, 0, aad, 0, salt.size)
    System.arraycopy(maskedTag, 0, aad, salt.size, maskedTag.size)
    System.arraycopy(aadLabel, 0, aad, salt.size + maskedTag.size, aadLabel.size)

    return try {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD(aad)
      val gcmOut = cipher.doFinal(compressed)
      val wStream = keystream(whKey, gcmOut.size)
      val whitened = ByteArray(gcmOut.size)
      for (i in gcmOut.indices) {
        val x = (gcmOut[i].toInt() and 0xFF) xor (wStream[i].toInt() and 0xFF)
        val shift = (i * 29 + (iv[i % GCM_IV_LEN].toInt() and 0xFF)) and 0xFF
        val s = (x + shift) and 0xFF
        whitened[i] = (((s and 0x0F) shl 4) or (s ushr 4)).toByte()
      }
      wStream.fill(0)

      val totalLen = maskedTag.size + salt.size + iv.size + whitened.size
      val out = ByteBuffer.allocate(totalLen)
      out.put(maskedTag)
      out.put(salt)
      out.put(iv)
      out.put(whitened)
      out.array()
    } finally {
      aesKey.fill(0)
      whKey.fill(0)
    }
  }

  fun tryUnlockA9xbdBytes(
    lockedBytes: ByteArray,
    masterKey32: ByteArray,
  ): ArLockDecrypted? {
    if (!isA9xbdBytes(lockedBytes, masterKey32)) return null
    val maskedTag = lockedBytes.copyOfRange(0, A9XBD_TAG_SIZE)
    val salt = lockedBytes.copyOfRange(A9XBD_TAG_SIZE, A9XBD_TAG_SIZE + SALT_SIZE)
    val ivStart = A9XBD_TAG_SIZE + SALT_SIZE
    val iv = lockedBytes.copyOfRange(ivStart, ivStart + GCM_IV_LEN)
    val whitened = lockedBytes.copyOfRange(ivStart + GCM_IV_LEN, lockedBytes.size)

    val aesKey = hmacSha256(
      key = masterKey32,
      label = "A9XBD_AES_V5|".toByteArray(Charsets.US_ASCII),
      data = salt,
    )
    val whKey = hmacSha256(
      key = masterKey32,
      label = "A9XBD_WH_V5|".toByteArray(Charsets.US_ASCII),
      data = iv,
    )
    val wStream = keystream(whKey, whitened.size)
    return try {
      val gcmOut = ByteArray(whitened.size)
      for (i in whitened.indices) {
        val b = whitened[i].toInt() and 0xFF
        val u = ((b and 0x0F) shl 4) or (b ushr 4)
        val shift = (i * 29 + (iv[i % GCM_IV_LEN].toInt() and 0xFF)) and 0xFF
        val s = (u - shift) and 0xFF
        gcmOut[i] = (s xor (wStream[i].toInt() and 0xFF)).toByte()
      }

      val aadLabel = "A9XBD_V5".toByteArray(Charsets.US_ASCII)
      val aad = ByteArray(salt.size + maskedTag.size + aadLabel.size)
      System.arraycopy(salt, 0, aad, 0, salt.size)
      System.arraycopy(maskedTag, 0, aad, salt.size, maskedTag.size)
      System.arraycopy(aadLabel, 0, aad, salt.size + maskedTag.size, aadLabel.size)

      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD(aad)
      val compressed = cipher.doFinal(gcmOut)
      val envelope = decompressZlib(compressed)
      if (envelope.size < 2) return null
      val buf = ByteBuffer.wrap(envelope)
      val nameLen = buf.short.toInt() and 0xFFFF
      if (nameLen > 240 || buf.remaining() < nameLen) return null
      val nameBytes = ByteArray(nameLen)
      buf.get(nameBytes)
      val origName = String(nameBytes, Charsets.UTF_8)
      val raw = ByteArray(buf.remaining())
      buf.get(raw)
      ArLockDecrypted(
        originalFileName = origName.ifBlank { "unlocked_file.bin" },
        rawBytes = raw,
      )
    } catch (_: Throwable) {
      null
    } finally {
      aesKey.fill(0)
      whKey.fill(0)
      wStream.fill(0)
    }
  }
}
