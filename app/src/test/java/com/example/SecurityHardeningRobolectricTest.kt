package com.example

import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.example.firebase.LocalVipVaultStore
import com.example.network.VercelApiClient
import com.example.network.VercelApiGenerator
import com.example.python.IntegrityGuard
import com.example.python.PyLockCipher
import com.example.python.RuntimeVault
import com.example.security.NativeShieldBridge
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecurityHardeningRobolectricTest {

  private fun loadCyberLut(context: Context): ByteArray {
    return context.assets.open("cyber_lut.dat").use { it.readBytes() }
  }

  @Test
  fun `runtime vault transport seal and unseal binds aad to slot kind version and app identity`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val lut = loadCyberLut(context)

    val freeBlob = RuntimeVault.sealArchiveSecretWithLut(
      appName = "ARIYAN GLORY PRO",
      packageName = "com.aistudio.pyrunner.kxqzmp",
      lut = lut,
      slotId = "free_slot",
      kind = "FREE",
      vaultVersion = 3L,
      plaintextSecret = "FreePass_#991",
    )
    assertNotNull(freeBlob)
    assertFalse(freeBlob!!.contains("FreePass_#991"))

    assertEquals(
      "FreePass_#991",
      RuntimeVault.unsealArchiveSecretWithLut(
        appName = "ARIYAN GLORY PRO",
        packageName = "com.aistudio.pyrunner.kxqzmp",
        lut = lut,
        slotId = "free_slot",
        kind = "FREE",
        vaultVersion = 3L,
        encryptedBlobB64 = freeBlob,
      ),
    )

    // Mismatched AAD or app identity must reject decryption
    assertNull(
      RuntimeVault.unsealArchiveSecretWithLut(
        appName = "ARIYAN GLORY PRO",
        packageName = "com.aistudio.pyrunner.kxqzmp",
        lut = lut,
        slotId = "other_slot",
        kind = "FREE",
        vaultVersion = 3L,
        encryptedBlobB64 = freeBlob,
      ),
    )
    assertNull(
      RuntimeVault.unsealArchiveSecretWithLut(
        appName = "ARIYAN GLORY PRO",
        packageName = "com.aistudio.pyrunner.kxqzmp",
        lut = lut,
        slotId = "free_slot",
        kind = "VIP",
        vaultVersion = 3L,
        encryptedBlobB64 = freeBlob,
      ),
    )
    assertNull(
      RuntimeVault.unsealArchiveSecretWithLut(
        appName = "ARIYAN GLORY PRO",
        packageName = "com.aistudio.pyrunner.kxqzmp",
        lut = lut,
        slotId = "free_slot",
        kind = "FREE",
        vaultVersion = 2L,
        encryptedBlobB64 = freeBlob,
      ),
    )
    assertNull(
      RuntimeVault.unsealArchiveSecretWithLut(
        appName = "Fake Clone",
        packageName = "com.aistudio.pyrunner.kxqzmp",
        lut = lut,
        slotId = "free_slot",
        kind = "FREE",
        vaultVersion = 3L,
        encryptedBlobB64 = freeBlob,
      ),
    )
  }

  @Test
  fun `local vip vault store enforces 30 day cap, purges device password caches, and keeps secrets outside shared prefs`() {
    assertEquals(720L, LocalVipVaultStore.MAX_VIP_HOURS)
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vaultDir = File(context.noBackupFilesDir, ".a9/.k").apply { mkdirs() }
    val legacyFreeSlot = File(vaultDir, "f_s5.bin").apply { writeText("legacy_free_secret") }
    val legacyVipSlot = File(vaultDir, "v_s5.bin").apply { writeText("legacy_vip_secret") }
    assertTrue(legacyFreeSlot.exists())
    assertTrue(legacyVipSlot.exists())

    val store = LocalVipVaultStore(context)
    // Passwords stay server-only; any legacy on-device slots must be purged on init
    assertFalse(legacyFreeSlot.exists())
    assertFalse(legacyVipSlot.exists())

    val deviceId = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    val now = System.currentTimeMillis()
    val forgedExpiry = now + 31249L * 24L * 3_600_000L // Forged 31249d crack attempt
    val saved = store.saveVipGrant(
      deviceId = deviceId,
      keyId = "ARIYAN-TEST-KEY1",
      redeemedAtMs = now,
      expiresAtMs = forgedExpiry,
      durationHours = 749_976L,
      serverClockOffsetMs = 0L,
      anchorServerMs = now,
      anchorElapsedMs = SystemClock.elapsedRealtime(),
    )

    assertEquals(LocalVipVaultStore.MAX_VIP_HOURS, saved.durationHours)
    assertTrue(saved.expiresAtMs - now <= LocalVipVaultStore.MAX_VIP_HOURS * 3_600_000L + 60_000L)

    val loaded = store.loadValidVipGrant(deviceId)
    assertNotNull(loaded)
    assertEquals(LocalVipVaultStore.MAX_VIP_HOURS, loaded!!.durationHours)

    // SharedPreferences must never contain plaintext grant keys
    val prefs = context.getSharedPreferences("vip_grant_v5_prefs", Context.MODE_PRIVATE)
    val allEntries = prefs.all.toString()
    assertFalse(allEntries.contains("ARIYAN-TEST-KEY1"))

    // Quota protection TTLs must remain 2.5h (9,000,000 ms) to prevent daily Spark quota exhaustion
    assertEquals(9_000_000L, LocalVipVaultStore.CONFIG_TTL_MS)
    assertEquals(9_000_000L, LocalVipVaultStore.POST_TTL_MS)
    assertEquals(9_000_000L, LocalVipVaultStore.BLOCKED_TTL_MS)
    assertTrue(LocalVipVaultStore.USER_CHECKIN_TTL_MS >= 24L * 3_600_000L)

    // Armed Vercel fallback persists monotonically and ignores blank overwrites
    store.saveGlobalConfig(
      com.example.firebase.GlobalAppConfigRecord(
        vercelApiUrl = "https://ariyan-shield.vercel.app/api/v5",
        vercelCertPins = "pin123",
      ),
    )
    store.saveGlobalConfig(com.example.firebase.GlobalAppConfigRecord())
    val (armedUrl, armedPins) = store.loadArmedVercelEndpoint()
    assertEquals("https://ariyan-shield.vercel.app/api/v5", armedUrl)
    assertEquals("pin123", armedPins)
  }

  @Test
  fun `pylock cipher encrypts to PYLOCK01 loader, decrypts in RAM, and rejects wrong password`() {
    val originalSource = """
      # -*- coding: utf-8 -*-
      def greet(name):
          return f"স্বাগতম {name}!"

      if __name__ == "__main__":
          print(greet("ARIYAN"))
    """.trimIndent() + "\n"

    val loaderScript = PyLockCipher.encryptToLoaderScript(
      sourceText = originalSource,
      password = "MyStrong#VipPassword2026",
    )

    assertTrue(PyLockCipher.isPyLockScript(loaderScript))
    assertFalse(loaderScript.contains("MyStrong#VipPassword2026"))
    assertFalse(loaderScript.contains("def greet"))
    assertTrue(loaderScript.contains("PYLOCK01"))

    val unlocked = PyLockCipher.tryUnlockLoader(loaderScript, "MyStrong#VipPassword2026")
    assertEquals(originalSource, unlocked)

    val wrong = PyLockCipher.tryUnlockLoader(loaderScript, "WrongPassword123")
    assertNull(wrong)
  }

  @Test
  fun `integrity guard tamper lock persists and clears cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IntegrityGuard.clearTamperLockForRobolectric(context)
    assertFalse(IntegrityGuard.isTamperLocked(context))
    assertNull(IntegrityGuard.permanentLockReason.value)

    IntegrityGuard.triggerPermanentCrackBlock(context, "TEST_TAMPER_DETECTED")
    assertTrue(IntegrityGuard.isTamperLocked(context))
    assertFalse(IntegrityGuard.isServerSyncedLockOnly(context))
    assertNotNull(IntegrityGuard.permanentLockReason.value)
    assertEquals("TEST_TAMPER_DETECTED", IntegrityGuard.getPendingTamperReport(context)?.first)

    // Admin unblock only clears server-synced locks, never raw local tamper locks unless cleared explicitly
    IntegrityGuard.clearServerSyncedLockOnUnblock(context)
    assertTrue(IntegrityGuard.isTamperLocked(context))

    IntegrityGuard.clearTamperLockForRobolectric(context)
    assertFalse(IntegrityGuard.isTamperLocked(context))
    assertNull(IntegrityGuard.permanentLockReason.value)
    assertNull(IntegrityGuard.getPendingTamperReport(context))

    // Server-synced ban lock on clean APK reinstall clears when Admin unblocks device
    IntegrityGuard.triggerServerBanLock(context, "SERVER_BAN_ACTIVE")
    assertTrue(IntegrityGuard.isTamperLocked(context))
    assertTrue(IntegrityGuard.isServerSyncedLockOnly(context))
    IntegrityGuard.clearServerSyncedLockOnUnblock(context)
    assertFalse(IntegrityGuard.isTamperLocked(context))
    assertNull(IntegrityGuard.permanentLockReason.value)
  }

  @Test
  fun `vercel api client normalizes urls and round-trips ephemeral aes-gcm envelope`() {
    assertEquals(
      "https://ariyan-shield.vercel.app/api/v5",
      VercelApiClient.normalizeVercelEndpoint("http://ariyan-shield.vercel.app"),
    )
    assertEquals(
      "https://ariyan-shield.vercel.app/api/v5",
      VercelApiClient.normalizeVercelEndpoint("https://ariyan-shield.vercel.app/api/v5/"),
    )
    assertEquals("", VercelApiClient.normalizeVercelEndpoint("https://localhost/api/v5"))
    assertEquals("", VercelApiClient.normalizeVercelEndpoint("https://192.168.1.50/api/v5"))
    assertEquals("", VercelApiClient.normalizeVercelEndpoint("https://172.16.0.1/api/v5"))
    assertEquals("", VercelApiClient.normalizeVercelEndpoint("https://169.254.169.254/api/v5"))
    assertEquals("", VercelApiClient.normalizeVercelEndpoint("https://[::1]/api/v5"))

    val hmac = VercelApiGenerator.generateHexSecret(32)
    val nonce = VercelApiClient.generateNonceHex(16)
    val ts = 1770000000000L
    val deviceId = "device_abc123"
    val key = VercelApiClient.deriveEphemeralResponseKey(hmac, nonce, ts, deviceId)
    val aad = "$nonce|$ts|$deviceId|VIP"
    val (iv, ct, tag) = VercelApiClient.encryptEphemeralEnvelope(key, "SuperSecretZipPass!#5", aad)

    assertEquals(
      "SuperSecretZipPass!#5",
      VercelApiClient.decryptEphemeralEnvelope(key, iv, ct, tag, aad),
    )
    assertNull(
      VercelApiClient.decryptEphemeralEnvelope(key, iv, ct, tag, "$nonce|$ts|$deviceId|FREE"),
    )
  }

  @Test
  fun `vercel api generator produces valid v5 handler, config, and env checklist`() {
    val hmac = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"
    val reqPass = "ReqPass@V5Shield99"
    val adminSecret = "AdminSecret#V5Shield"
    val masterKey = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    val js = VercelApiGenerator.generateApiHandlerJs(
      firestoreProjectId = "demo-project",
      firestoreDatabaseId = "custom-db",
      hmacSecret = hmac,
      requestPass = reqPass,
      adminSecret = adminSecret,
      masterKey = masterKey,
    )
    assertTrue(js.contains("const MIN_VERSION_CODE = 5"))
    assertTrue(js.contains("v5_blocked_devices"))
    assertTrue(js.contains("v5_vip_keys"))
    assertTrue(js.contains("v5_vercel_vault"))
    assertTrue(js.contains("resolveRuntimeConfig"))
    assertTrue(js.contains("renderBuiltInAdminHtml"))
    assertTrue(js.contains("op === 'panel-status'"))
    assertTrue(js.contains("op === 'panel-action'"))
    assertTrue(js.contains("op === 'verify-run'"))
    assertTrue(js.contains("op === 'report-crack'"))
    assertTrue(js.contains("deviceRegistry"))
    assertTrue(js.contains("crackRegistry"))
    assertTrue(js.contains("patchFirestoreDoc"))
    assertTrue(js.contains("demo-project"))
    assertTrue(js.contains("custom-db"))
    // Secrets are XOR-masked rather than emitted as raw plaintext strings
    assertFalse(js.contains(hmac))
    assertFalse(js.contains(reqPass))
    assertFalse(js.contains(adminSecret))
    assertFalse(js.contains(masterKey))

    val vercelJson = VercelApiGenerator.generateVercelJson()
    assertTrue(vercelJson.contains("api/v5.js"))

    val env = VercelApiGenerator.generateEnvChecklist(
      hmacSecret = "hmac1234",
      requestPass = "reqpass",
      adminSecret = "adminsec",
      masterKey = "masterkey",
      firestoreProjectId = "demo-project",
      firestoreDatabaseId = "custom-db",
    )
    assertTrue(env.contains("ARIYAN_HMAC_SECRET=hmac1234"))
    assertTrue(env.contains("ARIYAN_VAULT_MASTER_KEY=masterkey"))
    assertTrue(env.contains("FIRESTORE_DB_ID=custom-db"))
  }

  @Test
  fun `builtin gateway passport derives identical credentials deterministically per firebase project`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val first = RuntimeVault.resolveBuiltinGatewaySecrets(
      context = context,
      firebaseProjectId = "gen-lang-client-0998479162",
      firestoreDbId = "ai-studio-android-ariyangl-e57cfe62-b72c-4c05-9659-24c95bd45f60",
      adminEmail = "mdrajababof23456@gmail.com",
    )
    val second = RuntimeVault.resolveBuiltinGatewaySecrets(
      context = context,
      firebaseProjectId = "gen-lang-client-0998479162",
      firestoreDbId = "ai-studio-android-ariyangl-e57cfe62-b72c-4c05-9659-24c95bd45f60",
      adminEmail = "mdrajababof23456@gmail.com",
    )
    assertNotNull(first)
    assertEquals(first, second)
    assertEquals(64, first!!.hmacSecret.length)
    assertEquals(64, first.masterKey.length)
    assertEquals(24, first.requestPass.length)
    assertEquals(26, first.adminSecret.length)
  }

  @Test
  fun `arlock01 universal cipher encrypts any binary file, verifies auth tag, and rejects wrong password`() {
    val sampleBinary = ByteArray(2048) { idx -> ((idx * 37 + 11) and 0xFF).toByte() }
    val locked = PyLockCipher.encryptAnyFileBytes(
      rawBytes = sampleBinary,
      originalFileName = "secret_bundle.zip",
      password = "VaultPassword@#5",
    )

    assertTrue(PyLockCipher.isArLockBytes(locked))
    val unlocked = PyLockCipher.tryUnlockAnyFileBytes(locked, "VaultPassword@#5")
    assertNotNull(unlocked)
    assertEquals("secret_bundle.zip", unlocked!!.originalFileName)
    assertTrue(sampleBinary.contentEquals(unlocked.rawBytes))

    // Wrong password or tampered ciphertext must fail GCM tag verification
    assertNull(PyLockCipher.tryUnlockAnyFileBytes(locked, "WrongPassword!"))
    val tampered = locked.copyOf()
    tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
    assertNull(PyLockCipher.tryUnlockAnyFileBytes(tampered, "VaultPassword@#5"))
  }

  @Test
  fun `native shield language bundle, firestore db, and admin email match expected digests`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val langBundle = NativeShieldBridge.buildLanguageDigestInput(context)
    val digestHex = MessageDigest.getInstance("SHA-256")
      .digest(langBundle.toByteArray(Charsets.UTF_8))
      .joinToString("") { "%02x".format(it) }
    assertFalse(digestHex.isBlank())
    assertTrue(langBundle.startsWith("ARIYAN GLORY PRO|"))
    assertTrue(RuntimeVault.isFirestoreDbDigestValid("ai-studio-android-ariyangl-e57cfe62-b72c-4c05-9659-24c95bd45f60"))
    assertTrue(RuntimeVault.isAdminEmailDigestValid("mdrajababof23456@gmail.com"))
    assertEquals(
      "mdrajababof23456@gmail.com",
      com.example.firebase.VipAndPresenceRepository.ADMIN_EMAIL,
    )
  }

  @Test
  fun `arapp501 passwordless app-exclusive cipher blocks external execution and unlocks strictly via slot 9 key`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val masterKey = RuntimeVault.resolveAppExclusiveMasterKey(context)
    assertNotNull(masterKey)
    assertEquals(32, masterKey!!.size)

    val secretScript = """
      print("ARIYAN_RAM_ONLY")
      token = "top-secret-token"
    """.trimIndent() + "\n"

    val wrapped = PyLockCipher.encryptToAppExclusivePyScript(secretScript, "main.py", masterKey)
    assertTrue(PyLockCipher.isArAppScript(wrapped))
    assertTrue(wrapped.contains("Termux"))
    assertTrue(wrapped.contains("sys.exit(1)"))
    assertFalse(wrapped.contains("top-secret-token"))
    assertFalse(wrapped.contains("ARIYAN_RAM_ONLY"))

    val recovered = PyLockCipher.tryUnlockAppExclusivePyScript(wrapped, masterKey)
    assertNotNull(recovered)
    assertEquals("main.py", recovered!!.originalFileName)
    assertEquals(secretScript, String(recovered.rawBytes, Charsets.UTF_8))

    val wrongKey = ByteArray(32) { 0x5A }
    assertNull(PyLockCipher.tryUnlockAppExclusivePyScript(wrapped, wrongKey))

    val rawAsset = ByteArray(1024) { idx -> ((idx * 19 + 5) and 0xFF).toByte() }
    val sealedBytes = PyLockCipher.encryptAppExclusiveBytes(rawAsset, "hidden_asset.zip", masterKey)
    assertTrue(PyLockCipher.isArAppBytes(sealedBytes))
    val unsealed = PyLockCipher.tryUnlockAppExclusiveBytes(sealedBytes, masterKey)
    assertNotNull(unsealed)
    assertEquals("hidden_asset.zip", unsealed!!.originalFileName)
    assertTrue(rawAsset.contentEquals(unsealed.rawBytes))
    assertNull(PyLockCipher.tryUnlockAppExclusiveBytes(sealedBytes, wrongKey))
  }

  @Test
  fun `a9xbd opaque passwordless cloaking hides all format clues and unlocks strictly via slot 9 key`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val masterKey = RuntimeVault.resolveAppExclusiveMasterKey(context)!!
    val pyCode = """
      import os
      def secret_engine():
          return "HIDDEN_A9XBD_PAYLOAD"
    """.trimIndent() + "\n"
    val rawBytes = pyCode.toByteArray(Charsets.UTF_8)

    val cloaked = PyLockCipher.encryptA9xbdBytes(
      rawBytes = rawBytes,
      originalFileName = "myfil.py",
      masterKey32 = masterKey,
    )
    assertTrue(PyLockCipher.isA9xbdBytes(cloaked, masterKey))

    val cloakedText = String(cloaked, Charsets.ISO_8859_1)
    assertFalse(cloakedText.contains("PYLOCK"))
    assertFalse(cloakedText.contains("ARLOCK"))
    assertFalse(cloakedText.contains("ARAPP"))
    assertFalse(cloakedText.contains("A9XBD"))
    assertFalse(cloakedText.contains("myfil.py"))
    assertFalse(cloakedText.contains("secret_engine"))
    assertFalse(cloakedText.contains("HIDDEN_A9XBD_PAYLOAD"))

    val recovered = PyLockCipher.tryUnlockA9xbdBytes(cloaked, masterKey)
    assertNotNull(recovered)
    assertEquals("myfil.py", recovered!!.originalFileName)
    assertTrue(rawBytes.contentEquals(recovered.rawBytes))

    val wrongKey = ByteArray(32) { 0x3C }
    assertNull(PyLockCipher.tryUnlockA9xbdBytes(cloaked, wrongKey))

    val flipped = cloaked.copyOf()
    flipped[flipped.lastIndex] = (flipped[flipped.lastIndex].toInt() xor 0x01).toByte()
    assertNull(PyLockCipher.tryUnlockA9xbdBytes(flipped, masterKey))
  }

  @Test
  fun `persistent device shield id is deterministic across calls`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val id1 = com.example.firebase.VipAndPresenceRepository.computePersistentDeviceShieldId(context)
    val id2 = com.example.firebase.VipAndPresenceRepository.computePersistentDeviceShieldId(context)
    assertEquals(64, id1.length)
    assertEquals(id1, id2)
  }
}
