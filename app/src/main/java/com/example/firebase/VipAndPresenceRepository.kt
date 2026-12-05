package com.example.firebase

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaDrm
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import java.util.UUID
import com.example.BuildConfig
import com.example.R
import com.example.network.VercelApiClient
import com.example.network.VercelApiGenerator
import com.example.python.IntegrityGuard
import com.example.python.RuntimeVault
import com.example.security.PlayIntegrityHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed class VipActivationFailure(message: String) : Exception(message) {
  class InvalidFormat(msg: String) : VipActivationFailure(msg)
  class KeyNotFound(msg: String) : VipActivationFailure(msg)
  class KeyDisabled(msg: String) : VipActivationFailure(msg)
  class KeyLimitReached(msg: String) : VipActivationFailure(msg)
  class KeyExpired(msg: String) : VipActivationFailure(msg)
}

class VipAndPresenceRepository(
  context: Context,
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    context = context.applicationContext,
    db = FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id),
    ),
  )

  private val appContext: Context = context.applicationContext
  private val random = SecureRandom()
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val vaultStore = LocalVipVaultStore(appContext)

  @Volatile
  private var cachedOnlineSession: AdminSessionHandle? = loadPersistedSession()

  private fun loadPersistedSession(): AdminSessionHandle? {
    val sid = prefs.getString(KEY_SESSION_ID, "").orEmpty()
    val token = prefs.getString(KEY_LIST_TOKEN, "").orEmpty()
    val email = prefs.getString(KEY_ADMIN_EMAIL, "").orEmpty()
    val ver = prefs.getInt(KEY_PASS_VERSION, 1)
    return if (HEX64_REGEX.matches(sid) && HEX64_REGEX.matches(token) && email.isNotBlank()) {
      AdminSessionHandle(sessionId = sid, listToken = token, adminEmail = email, passwordVersion = ver)
    } else {
      null
    }
  }

  private fun persistOnlineSession(handle: AdminSessionHandle?) {
    cachedOnlineSession = handle
    if (handle == null) {
      prefs.edit()
        .remove(KEY_SESSION_ID)
        .remove(KEY_LIST_TOKEN)
        .remove(KEY_ADMIN_EMAIL)
        .remove(KEY_PASS_VERSION)
        .apply()
    } else {
      prefs.edit()
        .putString(KEY_SESSION_ID, handle.sessionId)
        .putString(KEY_LIST_TOKEN, handle.listToken)
        .putString(KEY_ADMIN_EMAIL, handle.adminEmail)
        .putInt(KEY_PASS_VERSION, handle.passwordVersion)
        .apply()
    }
  }

  fun currentOnlineSession(): AdminSessionHandle? = cachedOnlineSession

  private fun sha256Hex(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }

  private fun computePassHash(emailLower: String, password: String): String =
    sha256Hex("ARIYAN_PRO_ADMIN_V1|$emailLower|$password")

  private fun computeAuthBoxId(passHash: String): String =
    sha256Hex("BOX_V1|$passHash")

  private fun randomHex64(): String {
    val bytes = ByteArray(32)
    random.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  private suspend fun appendAdminOpIfNeeded(
    batch: WriteBatch,
    action: String,
    payload: MutableMap<String, Any>,
  ) {
    if (checkIsGoogleAdmin()) return
    val session = cachedOnlineSession
      ?: throw IllegalStateException("Admin session required.")
    val opId = randomHex64()
    batch.set(
      db.collection(COL_ADMIN_OPS).document(opId),
      mapOf(
        "opId" to opId,
        "sessionId" to session.sessionId,
        "action" to action,
        "createdAt" to FieldValue.serverTimestamp(),
      ),
    )
    payload["lastOpId"] = opId
  }

  @SuppressLint("HardwareIds")
  fun computeDeviceShieldId(context: Context): String {
    return Companion.computePersistentDeviceShieldId(context)
  }

  fun computeReadableDeviceName(): String {
    val manufacturer = Build.MANUFACTURER.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    val base = when {
      manufacturer.isEmpty() -> model
      model.isEmpty() -> manufacturer
      model.startsWith(manufacturer, ignoreCase = true) -> model
      else -> "${
        manufacturer.replaceFirstChar {
          if (it.isLowerCase()) it.titlecase() else it.toString()
        }
      } $model"
    }.ifBlank { "Android Device" }
    val osVersion = Build.VERSION.RELEASE.orEmpty().trim()
    return (if (osVersion.isNotBlank()) "$base (Android $osVersion)" else base).take(120)
  }

  suspend fun checkIsGoogleAdmin(): Boolean {
    val user = auth.currentUser ?: return false
    val resolvedEmail = user.email?.takeIf { it.isNotBlank() }
      ?: user.providerData.firstOrNull { !it.email.isNullOrBlank() }?.email.orEmpty()
    if (resolvedEmail.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified) {
      return true
    }
    return try {
      db.collection(COL_ADMINS).document(user.uid).get(Source.SERVER).await().exists()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      false
    }
  }

  suspend fun verifyOnlineAdminSessionValid(): Boolean {
    val session = cachedOnlineSession ?: return false
    return try {
      val snap = db.collection(COL_ADMIN_SESSIONS).document(session.sessionId).get(Source.SERVER).await()
      if (!snap.exists()) {
        persistOnlineSession(null)
        false
      } else {
        true
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseFirestoreException) {
      if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        persistOnlineSession(null)
      }
      false
    } catch (_: Exception) {
      false
    }
  }

  suspend fun checkIsAdmin(): Boolean {
    if (checkIsGoogleAdmin()) return true
    return verifyOnlineAdminSessionValid()
  }

  fun currentAdminEmail(): String {
    val user = auth.currentUser
    val googleEmail = user?.email?.takeIf { it.isNotBlank() }
      ?: user?.providerData?.firstOrNull { !it.email.isNullOrBlank() }?.email.orEmpty()
    if (googleEmail.isNotBlank()) return googleEmail
    return cachedOnlineSession?.adminEmail.orEmpty()
  }

  fun getLocalAdminLockoutStatus(): AdminLockoutStatus {
    val attempts = prefs.getInt(KEY_LOCKOUT_ATTEMPTS, 0).coerceAtLeast(0)
    val locked = prefs.getBoolean(KEY_LOCKOUT_BLOCKED, false) || attempts >= MAX_ADMIN_LOGIN_ATTEMPTS
    val reason = prefs.getString(KEY_LOCKOUT_REASON, "").orEmpty()
    return AdminLockoutStatus(failedAttempts = attempts, locked = locked, reason = reason)
  }

  private fun saveLocalAdminLockout(status: AdminLockoutStatus) {
    prefs.edit()
      .putInt(KEY_LOCKOUT_ATTEMPTS, status.failedAttempts.coerceIn(0, 50))
      .putBoolean(KEY_LOCKOUT_BLOCKED, status.locked || status.failedAttempts >= MAX_ADMIN_LOGIN_ATTEMPTS)
      .putString(KEY_LOCKOUT_REASON, status.reason.take(200))
      .apply()
  }

  suspend fun syncAndCheckAdminLockoutStatus(deviceId: String): AdminLockoutStatus {
    val local = getLocalAdminLockoutStatus()
    if (!HEX64_REGEX.matches(deviceId)) return local
    return try {
      val snap = db.collection(COL_ADMIN_LOCKOUTS).document(deviceId).get(Source.SERVER).await()
      if (!snap.exists()) {
        if (local.locked || local.failedAttempts > 0) {
          val cleared = AdminLockoutStatus(failedAttempts = 0, locked = false, reason = "")
          saveLocalAdminLockout(cleared)
          cleared
        } else {
          local
        }
      } else {
        val serverAttempts = (snap.getLong("failedAttempts") ?: 0L).toInt().coerceIn(0, 50)
        val serverLocked = snap.getBoolean("locked") == true
        val serverReason = snap.getString("reason").orEmpty()
        if (!serverLocked && serverAttempts == 0) {
          val unlocked = AdminLockoutStatus(failedAttempts = 0, locked = false, reason = "")
          saveLocalAdminLockout(unlocked)
          unlocked
        } else {
          val mergedAttempts = maxOf(local.failedAttempts, serverAttempts)
          val mergedLocked = local.locked || serverLocked || mergedAttempts >= MAX_ADMIN_LOGIN_ATTEMPTS
          val merged = AdminLockoutStatus(
            failedAttempts = mergedAttempts,
            locked = mergedLocked,
            reason = serverReason.ifBlank { local.reason },
          )
          saveLocalAdminLockout(merged)
          merged
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      local
    }
  }

  suspend fun recordFailedAdminLoginAttempt(
    deviceId: String,
    deviceName: String,
    reason: String,
  ): AdminLockoutStatus {
    val localCur = getLocalAdminLockoutStatus()
    val safeReason = reason.trim().ifBlank { "Invalid Admin login attempt" }.take(200)
    val localNextAttempts = (localCur.failedAttempts + 1).coerceIn(1, 50)
    val localNextLocked = localCur.locked || localNextAttempts >= MAX_ADMIN_LOGIN_ATTEMPTS
    var resultStatus = AdminLockoutStatus(
      failedAttempts = localNextAttempts,
      locked = localNextLocked,
      reason = if (localNextLocked) "Permanently blocked after $MAX_ADMIN_LOGIN_ATTEMPTS failed attempts" else safeReason,
    )
    saveLocalAdminLockout(resultStatus)

    if (!HEX64_REGEX.matches(deviceId)) return resultStatus
    val cleanName = deviceName.trim().ifBlank { "Android Device" }.take(120)
    val docRef = db.collection(COL_ADMIN_LOCKOUTS).document(deviceId)
    try {
      val existing = docRef.get(Source.SERVER).await()
      if (!existing.exists()) {
        docRef.set(
          mapOf(
            "deviceId" to deviceId,
            "deviceName" to cleanName,
            "failedAttempts" to 1,
            "locked" to false,
            "reason" to safeReason,
            "lastAttemptAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
        resultStatus = AdminLockoutStatus(maxOf(localNextAttempts, 1), localNextLocked, safeReason)
        saveLocalAdminLockout(resultStatus)
      } else {
        val curServer = (existing.getLong("failedAttempts") ?: 0L).toInt().coerceIn(0, 49)
        val existingLocked = existing.getBoolean("locked") == true
        val nextServer = (curServer + 1).coerceIn(1, 50)
        val nextLocked = existingLocked || nextServer >= MAX_ADMIN_LOGIN_ATTEMPTS
        val nextReason = if (nextLocked) {
          "Permanently blocked after $nextServer failed attempts"
        } else {
          safeReason
        }
        val updateMap = mutableMapOf<String, Any>(
          "deviceName" to cleanName,
          "failedAttempts" to nextServer,
          "locked" to nextLocked,
          "reason" to nextReason,
          "lastAttemptAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (nextLocked) {
          updateMap["lockedAt"] = FieldValue.serverTimestamp()
        }
        docRef.update(updateMap).await()
        val finalAttempts = maxOf(localNextAttempts, nextServer)
        val finalLocked = localNextLocked || nextLocked || finalAttempts >= MAX_ADMIN_LOGIN_ATTEMPTS
        resultStatus = AdminLockoutStatus(finalAttempts, finalLocked, nextReason)
        saveLocalAdminLockout(resultStatus)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
    }
    return resultStatus
  }

  suspend fun unlockAdminLockout(targetDeviceId: String, targetDeviceName: String): Result<Unit> {
    if (!HEX64_REGEX.matches(targetDeviceId)) {
      return Result.failure(IllegalArgumentException("Invalid device ID."))
    }
    val docPath = "$COL_ADMIN_LOCKOUTS/$targetDeviceId"
    return try {
      val docRef = db.collection(COL_ADMIN_LOCKOUTS).document(targetDeviceId)
      val snap = docRef.get(Source.SERVER).await()
      val batch = db.batch()
      val payload = mutableMapOf<String, Any>(
        "deviceId" to targetDeviceId,
        "deviceName" to targetDeviceName.trim().ifBlank { "Android Device" }.take(120),
        "failedAttempts" to 0,
        "locked" to false,
        "reason" to "Unlocked by Admin",
        "lastAttemptAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      appendAdminOpIfNeeded(batch, "UNLOCK_ADMIN_LOCKOUT", payload)
      if (snap.exists()) {
        batch.update(docRef, payload)
      } else {
        payload["createdAt"] = FieldValue.serverTimestamp()
        batch.set(docRef, payload)
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun signInAdminWithOnlineCredentials(
    rawEmail: String,
    rawPassword: String,
    deviceId: String,
    deviceName: String,
  ): AdminOnlineLoginOutcome {
    if (!IntegrityGuard.verifyOrExit(appContext) || !RuntimeVault.isAdminEmailDigestValid(ADMIN_EMAIL)) {
      return AdminOnlineLoginOutcome.NetworkOrConfigError("Integrity verification failed.")
    }
    val lockStatus = syncAndCheckAdminLockoutStatus(deviceId)
    if (lockStatus.locked) {
      return AdminOnlineLoginOutcome.DeviceLocked(
        message = "This device is permanently blocked from Admin login after ${lockStatus.failedAttempts} failed attempts.",
        attempts = lockStatus.failedAttempts,
      )
    }
    val cleanName = deviceName.trim().ifBlank { "Android Device" }.take(120)
    val emailLower = rawEmail.trim().lowercase()
    if (emailLower != ADMIN_EMAIL) {
      val nextLock = recordFailedAdminLoginAttempt(deviceId, cleanName, "Unauthorized Admin email attempt")
      if (nextLock.locked) {
        return AdminOnlineLoginOutcome.DeviceLocked(
          message = "This device is permanently blocked after $MAX_ADMIN_LOGIN_ATTEMPTS failed Admin login attempts.",
          attempts = nextLock.failedAttempts,
        )
      }
      return AdminOnlineLoginOutcome.NotAdminEmail(rawEmail.trim(), nextLock.failedAttempts, false)
    }
    if (rawPassword.isEmpty()) {
      return AdminOnlineLoginOutcome.WrongPassword("Please enter the Firebase Admin password.", lockStatus.failedAttempts, false)
    }

    val passHash = computePassHash(emailLower, rawPassword)
    val authBoxId = computeAuthBoxId(passHash)

    return try {
      val boxSnap = db.collection(COL_ADMIN_AUTH_BOXES).document(authBoxId).get(Source.SERVER).await()
      if (boxSnap.exists()) {
        val listToken = boxSnap.getString("listToken").orEmpty()
        val version = (boxSnap.getLong("passwordVersion") ?: 1L).toInt().coerceAtLeast(1)
        if (!HEX64_REGEX.matches(listToken)) {
          return AdminOnlineLoginOutcome.NetworkOrConfigError("Invalid vault configuration on server.")
        }
        val sessionId = randomHex64()
        db.collection(COL_ADMIN_SESSIONS).document(sessionId).set(
          mapOf(
            "sessionId" to sessionId,
            "deviceId" to deviceId,
            "deviceName" to cleanName,
            "adminEmail" to emailLower,
            "passHash" to passHash,
            "listToken" to listToken,
            "passwordVersion" to version,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
        val handle = AdminSessionHandle(
          sessionId = sessionId,
          listToken = listToken,
          adminEmail = emailLower,
          passwordVersion = version,
        )
        persistOnlineSession(handle)
        AdminOnlineLoginOutcome.Success(handle)
      } else {
        val newListToken = randomHex64()
        val sessionId = randomHex64()
        val batch = db.batch()
        batch.set(
          db.collection(COL_ADMIN_VAULT).document("credentials"),
          mapOf(
            "adminEmail" to emailLower,
            "passwordHash" to passHash,
            "listToken" to newListToken,
            "authBoxId" to authBoxId,
            "passwordVersion" to 1,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
        batch.set(
          db.collection(COL_ADMIN_AUTH_BOXES).document(authBoxId),
          mapOf(
            "authBoxId" to authBoxId,
            "adminEmail" to emailLower,
            "listToken" to newListToken,
            "passwordVersion" to 1,
            "createdAt" to FieldValue.serverTimestamp(),
          ),
        )
        batch.set(
          db.collection(COL_ADMIN_SESSIONS).document(sessionId),
          mapOf(
            "sessionId" to sessionId,
            "deviceId" to deviceId,
            "deviceName" to cleanName,
            "adminEmail" to emailLower,
            "passHash" to passHash,
            "listToken" to newListToken,
            "passwordVersion" to 1,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
        batch.commit().await()
        val handle = AdminSessionHandle(
          sessionId = sessionId,
          listToken = newListToken,
          adminEmail = emailLower,
          passwordVersion = 1,
        )
        persistOnlineSession(handle)
        AdminOnlineLoginOutcome.Success(handle)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseFirestoreException) {
      if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        val nextLock = recordFailedAdminLoginAttempt(deviceId, cleanName, "Wrong Admin password")
        if (nextLock.locked) {
          AdminOnlineLoginOutcome.DeviceLocked(
            message = "This device is permanently blocked after $MAX_ADMIN_LOGIN_ATTEMPTS failed Admin login attempts.",
            attempts = nextLock.failedAttempts,
          )
        } else {
          val remaining = (MAX_ADMIN_LOGIN_ATTEMPTS - nextLock.failedAttempts).coerceAtLeast(1)
          AdminOnlineLoginOutcome.WrongPassword(
            message = "Incorrect password! Attempt ${nextLock.failedAttempts}/$MAX_ADMIN_LOGIN_ATTEMPTS ($remaining left before permanent block).",
            attempts = nextLock.failedAttempts,
            locked = false,
          )
        }
      } else {
        AdminOnlineLoginOutcome.NetworkOrConfigError(
          e.localizedMessage ?: "Failed to connect to Firebase.",
        )
      }
    } catch (e: Exception) {
      AdminOnlineLoginOutcome.NetworkOrConfigError(
        e.localizedMessage ?: "Failed to verify Admin login.",
      )
    }
  }

  suspend fun signOutOnlineAdminSession() {
    val cur = cachedOnlineSession
    persistOnlineSession(null)
    if (cur != null) {
      try {
        db.collection(COL_ADMIN_SESSIONS).document(cur.sessionId).delete().await()
      } catch (_: Exception) {
      }
    }
  }

  suspend fun changeAdminOnlinePassword(
    currentPassword: String,
    newPassword: String,
    deviceId: String,
    deviceName: String,
  ): Result<AdminSessionHandle> {
    if (!IntegrityGuard.verifyOrExit(appContext) || !RuntimeVault.isAdminEmailDigestValid(ADMIN_EMAIL)) {
      return Result.failure(SecurityException("Integrity check failed."))
    }
    if (newPassword.length < 6) {
      return Result.failure(IllegalArgumentException("New password must be at least 6 characters long."))
    }
    val emailLower = ADMIN_EMAIL
    val oldPassHash = computePassHash(emailLower, currentPassword)
    val oldAuthBoxId = computeAuthBoxId(oldPassHash)
    val newPassHash = computePassHash(emailLower, newPassword)
    val newAuthBoxId = computeAuthBoxId(newPassHash)
    val newListToken = randomHex64()
    val cleanName = deviceName.trim().ifBlank { "Android Device" }.take(120)
    val isGoogle = checkIsGoogleAdmin()

    return try {
      val oldBoxSnap = db.collection(COL_ADMIN_AUTH_BOXES).document(oldAuthBoxId).get(Source.SERVER).await()
      if (!oldBoxSnap.exists()) {
        if (!isGoogle) {
          return Result.failure(IllegalArgumentException("Current password is incorrect."))
        }
        val initSessionId = cachedOnlineSession?.sessionId ?: randomHex64()
        val initBatch = db.batch()
        initBatch.set(
          db.collection(COL_ADMIN_VAULT).document("credentials"),
          mapOf(
            "adminEmail" to emailLower,
            "passwordHash" to newPassHash,
            "listToken" to newListToken,
            "authBoxId" to newAuthBoxId,
            "passwordVersion" to 1,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
        initBatch.set(
          db.collection(COL_ADMIN_AUTH_BOXES).document(newAuthBoxId),
          mapOf(
            "authBoxId" to newAuthBoxId,
            "adminEmail" to emailLower,
            "listToken" to newListToken,
            "passwordVersion" to 1,
            "createdAt" to FieldValue.serverTimestamp(),
          ),
        )
        initBatch.set(
          db.collection(COL_ADMIN_SESSIONS).document(initSessionId),
          mapOf(
            "sessionId" to initSessionId,
            "deviceId" to deviceId,
            "deviceName" to cleanName,
            "adminEmail" to emailLower,
            "passHash" to newPassHash,
            "listToken" to newListToken,
            "passwordVersion" to 1,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
        initBatch.commit().await()
        val handle = AdminSessionHandle(initSessionId, newListToken, emailLower, 1)
        persistOnlineSession(handle)
        return Result.success(handle)
      }

      val oldListToken = oldBoxSnap.getString("listToken").orEmpty()
      val curVersion = (oldBoxSnap.getLong("passwordVersion") ?: 1L).toInt().coerceAtLeast(1)
      val nextVersion = curVersion + 1
      val sessionId = cachedOnlineSession?.sessionId ?: randomHex64()
      val hadSessionDoc = cachedOnlineSession != null
      val opId = randomHex64()

      val oldKeyIds = if (HEX64_REGEX.matches(oldListToken)) {
        try {
          db.collection(COL_ADMIN_SPACES).document(oldListToken).collection("keys").get(Source.SERVER).await()
            .documents.map { it.id }
        } catch (_: Exception) {
          emptyList()
        }
      } else {
        emptyList()
      }
      val oldBlockedIds = if (HEX64_REGEX.matches(oldListToken)) {
        try {
          db.collection(COL_ADMIN_SPACES).document(oldListToken).collection("blocked").get(Source.SERVER).await()
            .documents.map { it.id }
        } catch (_: Exception) {
          emptyList()
        }
      } else {
        emptyList()
      }

      val oldSecretsData = if (HEX64_REGEX.matches(oldListToken)) {
        try {
          db.collection(COL_ADMIN_SPACES).document(oldListToken)
            .collection("vault").document("secrets")
            .get(Source.SERVER).await()
            .takeIf { it.exists() }
            ?.data
        } catch (_: Exception) {
          null
        }
      } else {
        null
      }

      val batch = db.batch()
      if (hadSessionDoc) {
        batch.set(
          db.collection(COL_ADMIN_OPS).document(opId),
          mapOf(
            "opId" to opId,
            "sessionId" to sessionId,
            "action" to "CHANGE_PASSWORD",
            "oldPassHash" to oldPassHash,
            "newPassHash" to newPassHash,
            "newListToken" to newListToken,
            "createdAt" to FieldValue.serverTimestamp(),
          ),
        )
      }

      val vaultPayload = mutableMapOf<String, Any>(
        "adminEmail" to emailLower,
        "passwordHash" to newPassHash,
        "listToken" to newListToken,
        "authBoxId" to newAuthBoxId,
        "passwordVersion" to nextVersion,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (hadSessionDoc) vaultPayload["lastOpId"] = opId
      batch.update(db.collection(COL_ADMIN_VAULT).document("credentials"), vaultPayload)

      val newBoxPayload = mutableMapOf<String, Any>(
        "authBoxId" to newAuthBoxId,
        "adminEmail" to emailLower,
        "listToken" to newListToken,
        "passwordVersion" to nextVersion,
        "createdAt" to FieldValue.serverTimestamp(),
      )
      if (hadSessionDoc) newBoxPayload["lastOpId"] = opId
      batch.set(db.collection(COL_ADMIN_AUTH_BOXES).document(newAuthBoxId), newBoxPayload)

      if (oldAuthBoxId != newAuthBoxId) {
        batch.delete(db.collection(COL_ADMIN_AUTH_BOXES).document(oldAuthBoxId))
      }

      if (hadSessionDoc) {
        batch.update(
          db.collection(COL_ADMIN_SESSIONS).document(sessionId),
          mapOf(
            "passHash" to newPassHash,
            "listToken" to newListToken,
            "passwordVersion" to nextVersion,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      } else {
        batch.set(
          db.collection(COL_ADMIN_SESSIONS).document(sessionId),
          mapOf(
            "sessionId" to sessionId,
            "deviceId" to deviceId,
            "deviceName" to cleanName,
            "adminEmail" to emailLower,
            "passHash" to newPassHash,
            "listToken" to newListToken,
            "passwordVersion" to nextVersion,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }

      batch.commit().await()

      if (oldKeyIds.isNotEmpty() || oldBlockedIds.isNotEmpty() || oldSecretsData != null) {
        try {
          val migBatch = db.batch()
          oldKeyIds.take(200).forEach { kid ->
            migBatch.set(
              db.collection(COL_ADMIN_SPACES).document(newListToken).collection("keys").document(kid),
              mapOf("keyId" to kid, "createdAt" to FieldValue.serverTimestamp()),
            )
          }
          oldBlockedIds.take(200).forEach { bid ->
            migBatch.set(
              db.collection(COL_ADMIN_SPACES).document(newListToken).collection("blocked").document(bid),
              mapOf("deviceId" to bid, "createdAt" to FieldValue.serverTimestamp()),
            )
          }
          if (oldSecretsData != null) {
            val secCopy = mutableMapOf<String, Any>(
              "freeEnc" to (oldSecretsData["freeEnc"] as? String).orEmpty(),
              "vipEnc" to (oldSecretsData["vipEnc"] as? String).orEmpty(),
              "vipSlotToken" to (oldSecretsData["vipSlotToken"] as? String).orEmpty(),
              "freeVaultVersion" to ((oldSecretsData["freeVaultVersion"] as? Number)?.toLong() ?: 0L),
              "vipVaultVersion" to ((oldSecretsData["vipVaultVersion"] as? Number)?.toLong() ?: 0L),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
            migBatch.set(
              db.collection(COL_ADMIN_SPACES).document(newListToken).collection("vault").document("secrets"),
              secCopy,
            )
          }
          migBatch.commit().await()
        } catch (_: Exception) {
        }
      }

      val updatedHandle = AdminSessionHandle(
        sessionId = sessionId,
        listToken = newListToken,
        adminEmail = emailLower,
        passwordVersion = nextVersion,
      )
      persistOnlineSession(updatedHandle)
      Result.success(updatedHandle)
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseFirestoreException) {
      if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        Result.failure(IllegalArgumentException("Password change denied — verify your current password."))
      } else {
        Result.failure(e)
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  // --- Zero-Live Local VIP + Cached One-Shot Reads ---

  fun loadCachedGlobalConfig(): GlobalAppConfigRecord = vaultStore.loadCachedGlobalConfig()

  fun loadCachedVipFreePost(): VipFreePostRecord = vaultStore.loadCachedVipFreePost()

  fun loadCurrentLocalVipAccess(
    deviceId: String,
    deviceName: String,
    isAdminKnown: Boolean = false,
    isGoogleAdminKnown: Boolean = false,
  ): VipAccessState {
    val grant = vaultStore.loadValidVipGrant(deviceId)
    val (blockedFlag, blockedReason) = vaultStore.loadCachedBlockedStatus()
    val effectiveBlocked = blockedFlag && !isAdminKnown
    val adminEmail = if (isAdminKnown) currentAdminEmail() else ""

    if (grant == null) {
      return VipAccessState(
        vipActive = false,
        activeKey = "",
        isAdmin = isAdminKnown,
        isGoogleAdmin = isGoogleAdminKnown,
        adminEmail = adminEmail,
        deviceShieldId = deviceId,
        deviceName = deviceName,
        isBlocked = effectiveBlocked,
        blockReason = if (effectiveBlocked) blockedReason else "",
      )
    }

    val remainingSec = computeRemainingSeconds(grant)
    if (remainingSec <= 0L) {
      vaultStore.clearVipGrant()
      return VipAccessState(
        vipActive = false,
        isAdmin = isAdminKnown,
        isGoogleAdmin = isGoogleAdminKnown,
        adminEmail = adminEmail,
        deviceShieldId = deviceId,
        deviceName = deviceName,
        isBlocked = effectiveBlocked,
        blockReason = if (effectiveBlocked) blockedReason else "",
      )
    }

    return VipAccessState(
      vipActive = true,
      activeKey = grant.keyId,
      expiresAtServerMs = grant.expiresAtMs,
      remainingSeconds = remainingSec,
      totalDurationSeconds = grant.totalDurationSeconds,
      isAdmin = isAdminKnown,
      isGoogleAdmin = isGoogleAdminKnown,
      adminEmail = adminEmail,
      deviceShieldId = deviceId,
      deviceName = deviceName,
      isBlocked = effectiveBlocked,
      blockReason = if (effectiveBlocked) blockedReason else "",
      serverClockOffsetMs = grant.serverClockOffsetMs,
      anchorServerMs = grant.anchorServerMs,
      anchorElapsedMs = grant.anchorElapsedMs,
    )
  }

  private fun computeRemainingSeconds(grant: SignedVipGrant): Long {
    val wallNow = System.currentTimeMillis() + grant.serverClockOffsetMs
    val elapsedNow = if (
      grant.anchorServerMs > 0L &&
      grant.anchorElapsedMs > 0L &&
      SystemClock.elapsedRealtime() >= grant.anchorElapsedMs
    ) {
      grant.anchorServerMs + (SystemClock.elapsedRealtime() - grant.anchorElapsedMs)
    } else {
      0L
    }
    val effectiveNow = maxOf(wallNow, elapsedNow)
    return ((grant.expiresAtMs - effectiveNow) / 1000L).coerceAtLeast(0L)
  }

  suspend fun fetchGlobalConfigOnce(force: Boolean = false): GlobalAppConfigRecord {
    if (!force && vaultStore.isConfigCacheFresh()) {
      return vaultStore.loadCachedGlobalConfig()
    }
    return try {
      val snap = db.collection(COL_APP_CONFIG).document("global").get(Source.SERVER).await()
      val config = if (!snap.exists()) {
        GlobalAppConfigRecord()
      } else {
        snap.toObject(
          GlobalAppConfigRecord::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ) ?: GlobalAppConfigRecord()
      }
      vaultStore.saveGlobalConfig(config)
      config
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      vaultStore.loadCachedGlobalConfig()
    }
  }

  suspend fun fetchVipFreePostOnce(force: Boolean = false): VipFreePostRecord {
    if (!force && vaultStore.isPostCacheFresh()) {
      return vaultStore.loadCachedVipFreePost()
    }
    return try {
      val snap = db.collection(COL_APP_POSTS).document("vip_free").get(Source.SERVER).await()
      val post = if (!snap.exists()) {
        VipFreePostRecord()
      } else {
        snap.toObject(
          VipFreePostRecord::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        ) ?: VipFreePostRecord()
      }
      vaultStore.saveVipFreePost(post)
      post
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      vaultStore.loadCachedVipFreePost()
    }
  }

  suspend fun checkBlockedDeviceRecordOnce(
    deviceId: String,
    force: Boolean = true,
  ): BlockedDeviceRecord? {
    if (!HEX64_REGEX.matches(deviceId)) return null
    if (!force && vaultStore.isBlockedCacheFresh()) {
      val (blocked, reason) = vaultStore.loadCachedBlockedStatus()
      return if (blocked) BlockedDeviceRecord(deviceId = deviceId, blocked = true, reason = reason) else null
    }
    return try {
      val snap = db.collection(COL_BLOCKED_DEVICES).document(deviceId).get(Source.SERVER).await()
      val blockedRec = if (snap.exists()) {
        snap.toObject(
          BlockedDeviceRecord::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
      } else {
        null
      }
      val blocked = blockedRec?.blocked == true
      val reason = if (blocked) blockedRec?.reason.orEmpty() else ""
      vaultStore.saveBlockedStatus(blocked, reason)
      if (blocked) blockedRec else null
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      val (blocked, reason) = vaultStore.loadCachedBlockedStatus()
      if (blocked) BlockedDeviceRecord(deviceId = deviceId, blocked = true, reason = reason) else null
    }
  }

  suspend fun checkBlockedStatusOnce(deviceId: String, force: Boolean = true): Pair<Boolean, String> {
    val rec = checkBlockedDeviceRecordOnce(deviceId, force = force)
    return if (rec != null && rec.blocked) {
      true to rec.reason
    } else {
      false to ""
    }
  }

  private suspend fun reportCrackToVercelIndependent(
    deviceId: String,
    deviceName: String,
    reason: String,
    appVer: String,
  ): Boolean {
    return try {
      val (armedUrl, armedPins) = vaultStore.loadArmedVercelEndpoint()
      val cachedCfg = loadCachedGlobalConfig()
      val effectiveUrl = cachedCfg.vercelApiUrl.ifBlank { armedUrl }.trim()
      val effectivePins = cachedCfg.vercelCertPins.ifBlank { armedPins }.trim()
      if (effectiveUrl.isBlank()) return false
      val builtin = resolveBuiltinGatewayCredentials()
      val effHmac = cachedCfg.vercelHmacKey.ifBlank { builtin?.hmacSecret.orEmpty() }
      val effReqPass = cachedCfg.vercelRequestPass.ifBlank { builtin?.requestPass.orEmpty() }
      val certSha = IntegrityGuard.getSigningCertSha256(appContext)
      VercelApiClient.reportCrackAttempt(
        rawUrl = effectiveUrl,
        certPinsCsv = effectivePins,
        hmacSecret = effHmac,
        requestPass = effReqPass,
        deviceId = deviceId,
        deviceName = deviceName,
        reason = reason,
        apkCertSha256 = certSha,
        appVersion = appVer,
      )
    } catch (_: Throwable) {
      false
    }
  }

  suspend fun reportTamperBan(
    deviceId: String,
    deviceName: String,
    reason: String,
  ): Boolean {
    if (!HEX64_REGEX.matches(deviceId)) return false
    val cleanName = deviceName.trim().ifBlank { "Android Device" }.take(120)
    val cleanReason = reason.trim().ifBlank { "App tampering / crack attempt detected" }.take(200)
    val appVer = BuildConfig.VERSION_NAME.ifBlank { "5.0" }.take(24)
    val alertId = randomHex64()
    val vercelReported = reportCrackToVercelIndependent(deviceId, cleanName, cleanReason, appVer)
    val firestoreReported = try {
      val blockRef = db.collection(COL_BLOCKED_DEVICES).document(deviceId)
      val existing = try {
        blockRef.get(Source.SERVER).await()
      } catch (_: Exception) {
        null
      }
      val batch = db.batch()
      if (existing != null && existing.exists()) {
        batch.update(
          blockRef,
          mapOf(
            "deviceName" to cleanName,
            "reason" to cleanReason,
            "source" to "TAMPER_SHIELD",
            "appVersion" to appVer,
            "blocked" to true,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      } else {
        batch.set(
          blockRef,
          mapOf(
            "deviceId" to deviceId,
            "deviceName" to cleanName,
            "reason" to cleanReason,
            "source" to "TAMPER_SHIELD",
            "appVersion" to appVer,
            "blocked" to true,
            "blockedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.set(
        db.collection(COL_TAMPER_ALERTS).document(alertId),
        mapOf(
          "alertId" to alertId,
          "deviceId" to deviceId,
          "deviceName" to cleanName,
          "reason" to cleanReason,
          "source" to "TAMPER_SHIELD",
          "appVersion" to appVer,
          "read" to false,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.commit().await()
      true
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      false
    }
    if (firestoreReported || vercelReported) {
      vaultStore.saveBlockedStatus(true, cleanReason)
      IntegrityGuard.clearPendingTamperReport(appContext)
      return true
    }
    return false
  }

  suspend fun flushPendingTamperReports(deviceId: String, deviceName: String) {
    val pending = IntegrityGuard.getPendingTamperReport(appContext) ?: return
    reportTamperBan(deviceId, deviceName, pending.first)
  }

  private class ThirtyDayLimitViolation(message: String) : Exception(message)

  private suspend fun triggerThirtyDayLimitBan(
    deviceId: String,
    deviceName: String,
    reason: String,
  ) {
    clearLocalVipGrant()
    reportTamperBan(deviceId, deviceName, reason)
    IntegrityGuard.triggerServerBanLock(appContext, reason)
  }

  suspend fun verifyVipAccessOnlineOnce(
    deviceId: String,
    deviceName: String,
    forceBlockedCheck: Boolean = true,
  ): Result<VipAccessState> {
    val isGoogleAdmin = checkIsGoogleAdmin()
    val isAdmin = isGoogleAdmin || verifyOnlineAdminSessionValid()
    val adminEmail = if (isAdmin) currentAdminEmail() else ""
    val (rawBlocked, blockReason) = checkBlockedStatusOnce(deviceId, force = forceBlockedCheck)
    val isBlocked = rawBlocked && !isAdmin

    val localGrant = vaultStore.loadValidVipGrant(deviceId)
      ?: return Result.success(
        VipAccessState(
          vipActive = false,
          isAdmin = isAdmin,
          isGoogleAdmin = isGoogleAdmin,
          adminEmail = adminEmail,
          deviceShieldId = deviceId,
          deviceName = deviceName,
          isBlocked = isBlocked,
          blockReason = if (isBlocked) blockReason else "",
        ),
      )

    if (isBlocked) {
      vaultStore.clearVipGrant()
      return Result.success(
        VipAccessState(
          vipActive = false,
          isAdmin = false,
          isGoogleAdmin = false,
          deviceShieldId = deviceId,
          deviceName = deviceName,
          isBlocked = true,
          blockReason = blockReason,
        ),
      )
    }

    val keyPath = "$COL_VIP_KEYS/${localGrant.keyId}"
    return try {
      val keyRef = db.collection(COL_VIP_KEYS).document(localGrant.keyId)
      val keySnap = keyRef.get(Source.SERVER).await()
      if (!keySnap.exists()) {
        vaultStore.clearVipGrant()
        return Result.success(
          VipAccessState(
            vipActive = false,
            isAdmin = isAdmin,
            isGoogleAdmin = isGoogleAdmin,
            adminEmail = adminEmail,
            deviceShieldId = deviceId,
            deviceName = deviceName,
          ),
        )
      }
      val keyRecord = keySnap.toObject(
        VipKeyRecord::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
      )
      if (keyRecord == null || !keyRecord.active || keyRecord.deleted) {
        vaultStore.clearVipGrant()
        return Result.success(
          VipAccessState(
            vipActive = false,
            isAdmin = isAdmin,
            isGoogleAdmin = isGoogleAdmin,
            adminEmail = adminEmail,
            deviceShieldId = deviceId,
            deviceName = deviceName,
          ),
        )
      }

      val rawDays = keyRecord.durationDays.toLong()
      val rawHours = if (keyRecord.durationHours > 0L) {
        keyRecord.durationHours
      } else {
        rawDays * 24L
      }
      if ((rawHours > LocalVipVaultStore.MAX_VIP_HOURS || rawDays > 30L) && !isAdmin) {
        val banReason = "VIP license exceeds 30-day (720h) maximum limit."
        triggerThirtyDayLimitBan(deviceId, deviceName, banReason)
        return Result.success(
          VipAccessState(
            vipActive = false,
            isBlocked = true,
            blockReason = banReason,
            isAdmin = false,
            isGoogleAdmin = false,
            adminEmail = "",
            deviceShieldId = deviceId,
            deviceName = deviceName,
          ),
        )
      }
      if (rawHours <= 0L) {
        vaultStore.clearVipGrant()
        return Result.success(
          VipAccessState(
            vipActive = false,
            isAdmin = isAdmin,
            isGoogleAdmin = isGoogleAdmin,
            adminEmail = adminEmail,
            deviceShieldId = deviceId,
            deviceName = deviceName,
          ),
        )
      }

      val redemptionRef = keyRef.collection("redemptions").document(deviceId)
      var hasServerRedemption = false
      var redeemedMs = localGrant.redeemedAtMs

      val redSnap = try {
        redemptionRef.get(Source.SERVER).await()
      } catch (e: FirebaseFirestoreException) {
        if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) null else throw e
      }
      if (redSnap != null && redSnap.exists()) {
        hasServerRedemption = true
        redeemedMs = redSnap.getTimestamp("redeemedAt")?.toDate()?.time ?: redeemedMs
      } else if (keyRecord.effectiveMaxUsers == 1 && keyRecord.usedByDeviceId == deviceId) {
        // Legacy single-device key before redemptions subcollection existed
        hasServerRedemption = true
        redeemedMs = keyRecord.redeemedAt?.toDate()?.time ?: redeemedMs
      }

      if (!hasServerRedemption || redeemedMs <= 0L) {
        vaultStore.clearVipGrant()
        return Result.success(
          VipAccessState(
            vipActive = false,
            isAdmin = isAdmin,
            isGoogleAdmin = isGoogleAdmin,
            adminEmail = adminEmail,
            deviceShieldId = deviceId,
            deviceName = deviceName,
          ),
        )
      }

      val nowWall = System.currentTimeMillis()
      val nowElapsed = SystemClock.elapsedRealtime()
      val freshOffsetMs = localGrant.serverClockOffsetMs
      val wallEstimate = nowWall + freshOffsetMs
      val monotonicEstimate = if (
        localGrant.anchorServerMs > 0L &&
        localGrant.anchorElapsedMs > 0L &&
        nowElapsed >= localGrant.anchorElapsedMs
      ) {
        localGrant.anchorServerMs + (nowElapsed - localGrant.anchorElapsedMs)
      } else {
        0L
      }
      val effectiveServerNow = maxOf(wallEstimate, monotonicEstimate)
      val durationHours = computeKeyDurationHours(keyRecord)
      val expiresAtMs = redeemedMs + durationHours * 3_600_000L
      val maxAllowedEndMs = effectiveServerNow + (LocalVipVaultStore.MAX_VIP_HOURS * 3_600_000L) + 120_000L
      if (!isAdmin && expiresAtMs > maxAllowedEndMs) {
        val banReason = "VIP window exceeded 30-day (720h) limit — device blocked."
        triggerThirtyDayLimitBan(deviceId, deviceName, banReason)
        return Result.success(
          VipAccessState(
            vipActive = false,
            isBlocked = true,
            blockReason = banReason,
            isAdmin = false,
            isGoogleAdmin = false,
            adminEmail = "",
            deviceShieldId = deviceId,
            deviceName = deviceName,
          ),
        )
      }
      if (effectiveServerNow + 300_000L < redeemedMs || effectiveServerNow >= expiresAtMs) {
        vaultStore.clearVipGrant()
        return Result.success(
          VipAccessState(
            vipActive = false,
            isAdmin = isAdmin,
            isGoogleAdmin = isGoogleAdmin,
            adminEmail = adminEmail,
            deviceShieldId = deviceId,
            deviceName = deviceName,
          ),
        )
      }

      val freshAnchorServerMs = maxOf(localGrant.anchorServerMs, effectiveServerNow)

      val updatedGrant = vaultStore.saveVipGrant(
        deviceId = deviceId,
        keyId = localGrant.keyId,
        redeemedAtMs = redeemedMs,
        expiresAtMs = expiresAtMs,
        durationHours = durationHours,
        serverClockOffsetMs = freshOffsetMs,
        anchorServerMs = freshAnchorServerMs,
        anchorElapsedMs = nowElapsed,
      )
      val remainingSec = computeRemainingSeconds(updatedGrant)
      if (remainingSec <= 0L) {
        vaultStore.clearVipGrant()
        Result.success(
          VipAccessState(
            vipActive = false,
            isAdmin = isAdmin,
            isGoogleAdmin = isGoogleAdmin,
            adminEmail = adminEmail,
            deviceShieldId = deviceId,
            deviceName = deviceName,
          ),
        )
      } else {
        Result.success(
          VipAccessState(
            vipActive = true,
            activeKey = updatedGrant.keyId,
            expiresAtServerMs = updatedGrant.expiresAtMs,
            remainingSeconds = remainingSec,
            totalDurationSeconds = updatedGrant.totalDurationSeconds,
            isAdmin = isAdmin,
            isGoogleAdmin = isGoogleAdmin,
            adminEmail = adminEmail,
            deviceShieldId = deviceId,
            deviceName = deviceName,
            serverClockOffsetMs = updatedGrant.serverClockOffsetMs,
            anchorServerMs = updatedGrant.anchorServerMs,
            anchorElapsedMs = updatedGrant.anchorElapsedMs,
            vipSlotToken = keyRecord.vipSlotToken,
            vipVaultVersion = keyRecord.vipVaultVersion,
          ),
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, keyPath)
      Result.failure(e)
    }
  }

  private fun computeKeyDurationHours(record: VipKeyRecord?): Long {
    if (record == null) return 24L
    if (record.durationHours > 0L) return record.durationHours.coerceIn(1L, 720L)
    return (record.durationDays.toLong().coerceIn(1L, 30L) * 24L).coerceIn(1L, 720L)
  }

  fun clearLocalVipGrant() {
    invalidateRamVaultSecretCache()
    vaultStore.clearVipGrant()
  }

  suspend fun activateVipKey(
    rawKey: String,
    deviceId: String,
    deviceName: String,
    pauseNewRedemptions: Boolean = false,
  ): Result<VipAccessState> {
    if (!IntegrityGuard.verifyOrExit(appContext)) {
      return Result.failure(SecurityException("Integrity verification failed."))
    }
    val cleanKey = rawKey.trim()
    if (!KEY_REGEX.matches(cleanKey)) {
      return Result.failure(VipActivationFailure.InvalidFormat("Invalid key format."))
    }
    val cleanName = deviceName.trim().ifBlank { "Android Device" }.take(120)
    val signedInUser = auth.currentUser
    val uid = signedInUser?.uid.orEmpty()
    val userEmail = signedInUser?.email.orEmpty().take(200)
    val isGoogleAdmin = checkIsGoogleAdmin()
    val isAdmin = isGoogleAdmin || (cachedOnlineSession != null)
    val adminEmail = if (isAdmin) currentAdminEmail() else ""

    val (blocked, reason) = checkBlockedStatusOnce(deviceId, force = true)
    if (blocked && !isAdmin) {
      return Result.failure(
        VipActivationFailure.KeyDisabled(
          reason.ifBlank { "This device is currently blocked by Admin." },
        ),
      )
    }

    val keyPath = "$COL_VIP_KEYS/$cleanKey"
    return try {
      val keyRef = db.collection(COL_VIP_KEYS).document(cleanKey)
      val redemptionRef = keyRef.collection("redemptions").document(deviceId)

      val (durationHours, existingRedeemedMs, isNewClaim) = db.runTransaction { tx ->
        val snap = tx.get(keyRef)
        val existingRedemption = tx.get(redemptionRef)
        if (!snap.exists()) {
          throw VipActivationFailure.KeyNotFound("Wrong Key! Invalid VIP key.")
        }
        val active = snap.getBoolean("active") == true
        val deleted = snap.getBoolean("deleted") == true
        if (!active || deleted) {
          throw VipActivationFailure.KeyDisabled("This VIP key has been disabled by Admin.")
        }
        val maxUsers = (snap.getLong("maxUsers") ?: 1L).coerceIn(1L, 10000L)
        val legacyUsed = snap.getBoolean("used") == true
        val curUsedCount = (snap.getLong("usedCount") ?: if (legacyUsed) 1L else 0L).coerceAtLeast(0L)
        val legacyDevice = snap.getString("usedByDeviceId").orEmpty()
        val days = (snap.getLong("durationDays") ?: 0L)
        val rawHrs = (snap.getLong("durationHours") ?: if (days > 0L) days * 24L else 24L)
        if ((days > 30L || rawHrs > LocalVipVaultStore.MAX_VIP_HOURS) && !isAdmin) {
          throw ThirtyDayLimitViolation("Tampered VIP key exceeds 30-day (720h) limit.")
        }
        val hrs = rawHrs.coerceIn(1L, LocalVipVaultStore.MAX_VIP_HOURS)

        if (existingRedemption.exists() || (curUsedCount == 1L && maxUsers == 1L && legacyDevice == deviceId)) {
          val redeemedMs = existingRedemption.getTimestamp("redeemedAt")?.toDate()?.time
            ?: snap.getTimestamp("redeemedAt")?.toDate()?.time
            ?: 0L
          Triple(hrs, redeemedMs, false)
        } else {
          if (pauseNewRedemptions && !isAdmin) {
            throw VipActivationFailure.KeyDisabled("New VIP key activations are temporarily paused by Admin.")
          }
          if (curUsedCount >= maxUsers) {
            throw VipActivationFailure.KeyLimitReached(
              "This VIP key has reached its maximum limit ($maxUsers devices).",
            )
          }
          val nextCount = curUsedCount + 1L
          tx.set(
            redemptionRef,
            mapOf(
              "deviceId" to deviceId,
              "deviceName" to cleanName,
              "uid" to uid,
              "redeemedAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          tx.update(
            keyRef,
            mapOf(
              "usedCount" to nextCount,
              "used" to (nextCount >= maxUsers),
              "usedByUid" to uid,
              "usedByDeviceId" to deviceId,
              "usedByDeviceName" to cleanName,
              "usedByEmail" to userEmail,
              "redeemedAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          Triple(hrs, 0L, true)
        }
      }.await()

      var serverNowMs = 0L
      val redeemedMs: Long = if (isNewClaim || existingRedeemedMs <= 0L) {
        val verifiedRedemption = try {
          redemptionRef.get(Source.SERVER).await()
        } catch (_: Exception) {
          null
        }
        val ts = (verifiedRedemption?.getTimestamp("redeemedAt") ?: Timestamp.now()).toDate().time
        serverNowMs = verifiedRedemption?.getTimestamp("updatedAt")?.toDate()?.time ?: ts
        ts
      } else {
        try {
          redemptionRef.update("updatedAt", FieldValue.serverTimestamp()).await()
          val refreshed = redemptionRef.get(Source.SERVER).await()
          serverNowMs = refreshed.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
        } catch (_: Exception) {
        }
        existingRedeemedMs
      }

      val expiresMs = redeemedMs + durationHours * 3_600_000L
      val nowElapsed = SystemClock.elapsedRealtime()
      val effectiveServerNow = if (serverNowMs > 0L) serverNowMs else System.currentTimeMillis()
      val serverOffsetMs = if (serverNowMs > 0L) (serverNowMs - System.currentTimeMillis()) else 0L
      val anchorServerMs = effectiveServerNow
      val remainingSec = ((expiresMs - effectiveServerNow) / 1000L).coerceAtLeast(0L)

      if (!isAdmin && remainingSec > LocalVipVaultStore.MAX_VIP_HOURS * 3600L + 120L) {
        val banReason = "VIP activation exceeded 30-day (720h) maximum limit."
        triggerThirtyDayLimitBan(deviceId, cleanName, banReason)
        return Result.failure(VipActivationFailure.KeyDisabled(banReason))
      }

      if (redeemedMs <= 0L || effectiveServerNow + 300_000L < redeemedMs || remainingSec <= 0L) {
        vaultStore.clearVipGrant()
        return Result.failure(VipActivationFailure.KeyExpired("This VIP key has expired."))
      }

      invalidateRamVaultSecretCache()
      val saved = vaultStore.saveVipGrant(
        deviceId = deviceId,
        keyId = cleanKey,
        redeemedAtMs = redeemedMs,
        expiresAtMs = expiresMs,
        durationHours = durationHours,
        serverClockOffsetMs = serverOffsetMs,
        anchorServerMs = anchorServerMs,
        anchorElapsedMs = nowElapsed,
      )

      Result.success(
        VipAccessState(
          vipActive = true,
          activeKey = saved.keyId,
          expiresAtServerMs = saved.expiresAtMs,
          remainingSeconds = remainingSec,
          totalDurationSeconds = saved.totalDurationSeconds,
          isAdmin = isAdmin,
          isGoogleAdmin = isGoogleAdmin,
          adminEmail = adminEmail,
          deviceShieldId = deviceId,
          deviceName = cleanName,
          serverClockOffsetMs = saved.serverClockOffsetMs,
          anchorServerMs = saved.anchorServerMs,
          anchorElapsedMs = saved.anchorElapsedMs,
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (over: ThirtyDayLimitViolation) {
      val banReason = over.message ?: "Tampered VIP key exceeds 30-day (720h) limit."
      triggerThirtyDayLimitBan(deviceId, cleanName, banReason)
      Result.failure(VipActivationFailure.KeyDisabled(banReason))
    } catch (e: VipActivationFailure) {
      Result.failure(e)
    } catch (e: Exception) {
      val limitErr = generateSequence(e as Throwable) { it.cause }
        .filterIsInstance<ThirtyDayLimitViolation>()
        .firstOrNull()
      if (limitErr != null) {
        val banReason = limitErr.message ?: "Tampered VIP key exceeds 30-day (720h) limit."
        triggerThirtyDayLimitBan(deviceId, cleanName, banReason)
        return Result.failure(VipActivationFailure.KeyDisabled(banReason))
      }
      handleFirestoreError(e, OperationType.WRITE, keyPath)
      val root = generateSequence(e as Throwable) { it.cause }
        .filterIsInstance<VipActivationFailure>()
        .firstOrNull()
      if (root != null) {
        Result.failure(root)
      } else {
        Result.failure(e)
      }
    }
  }

  // --- 12h Throttled User Check-In & 2.5h Cached Admin User Directory ---

  fun loadCachedAdminUsers(): List<AppUserRecord> = vaultStore.loadCachedUserDirectory()

  fun getAdminUsersCachedAtMs(): Long = vaultStore.getUserDirectoryCachedAtMs()

  suspend fun registerUserCheckInIfNeeded(
    deviceId: String,
    deviceName: String,
    appVersion: String,
    vipActive: Boolean,
  ) {
    if (!HEX64_REGEX.matches(deviceId)) return
    val cleanVersion = appVersion.trim().ifBlank { "5.0" }.take(24)
    if (!vaultStore.shouldCheckInUser(vipActive, cleanVersion)) return
    val cleanName = deviceName.trim().ifBlank { "Android Device" }.take(120)
    try {
      val docRef = db.collection(COL_APP_USERS).document(deviceId)
      val snap = docRef.get(Source.SERVER).await()
      if (snap.exists()) {
        docRef.update(
          mapOf(
            "deviceName" to cleanName,
            "appVersion" to cleanVersion,
            "vipActive" to vipActive,
            "lastSeenAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
      } else {
        docRef.set(
          mapOf(
            "deviceId" to deviceId,
            "deviceName" to cleanName,
            "appVersion" to cleanVersion,
            "vipActive" to vipActive,
            "firstSeenAt" to FieldValue.serverTimestamp(),
            "lastSeenAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
      }
      vaultStore.markUserCheckedIn(vipActive, cleanVersion)
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
    }
  }

  suspend fun fetchAdminUsersDirectoryOnce(force: Boolean = false): Pair<List<AppUserRecord>, Long> {
    if (!force && vaultStore.isUserDirectoryCacheFresh()) {
      return vaultStore.loadCachedUserDirectory() to vaultStore.getUserDirectoryCachedAtMs()
    }
    return try {
      val snap = db.collection(COL_APP_USERS)
        .orderBy("lastSeenAt", Query.Direction.DESCENDING)
        .limit(150)
        .get(Source.SERVER)
        .await()
      val list = snap.toObjects(
        AppUserRecord::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
      ).sortedByDescending { it.lastSeenAt ?: it.firstSeenAt ?: Timestamp(0, 0) }
      val cachedAtMs = vaultStore.saveUserDirectory(list)
      list to cachedAtMs
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      vaultStore.loadCachedUserDirectory() to vaultStore.getUserDirectoryCachedAtMs()
    }
  }

  // --- One-Shot Admin Dashboard Loader (Zero .snapshots()) ---

  suspend fun fetchAdminDashboardData(forceUsers: Boolean = false): Result<AdminDashboardSnapshot> = try {
    val isGoogle = checkIsGoogleAdmin()
    coroutineScope {
      val keysDeferred = async { fetchAdminVipKeysOnce(isGoogle) }
      val blockedDeferred = async { fetchAdminBlockedDevicesOnce(isGoogle) }
      val lockoutsDeferred = async { fetchAdminLockoutsOnce(isGoogle) }
      val alertsDeferred = async { fetchAdminTamperAlertsOnce(isGoogle) }
      val usersDeferred = async { fetchAdminUsersDirectoryOnce(force = forceUsers) }
      val (users, usersCachedAt) = usersDeferred.await()
      Result.success(
        AdminDashboardSnapshot(
          keys = keysDeferred.await(),
          blockedDevices = blockedDeferred.await(),
          lockouts = lockoutsDeferred.await(),
          tamperAlerts = alertsDeferred.await(),
          users = users,
          usersCachedAtMs = usersCachedAt,
        ),
      )
    }
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.LIST, COL_VIP_KEYS)
    Result.failure(e)
  }

  private suspend fun fetchAdminVipKeysOnce(isGoogleAdmin: Boolean): List<VipKeyRecord> {
    if (isGoogleAdmin) {
      val snap = db.collection(COL_VIP_KEYS).get(Source.SERVER).await()
      return snap.toObjects(
        VipKeyRecord::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
      ).filter { !it.deleted }
        .sortedByDescending { it.createdAt ?: it.redeemedAt ?: Timestamp(0, 0) }
    }
    val listToken = cachedOnlineSession?.listToken.orEmpty()
    if (!HEX64_REGEX.matches(listToken)) return emptyList()
    val ids = db.collection(COL_ADMIN_SPACES).document(listToken).collection("keys")
      .get(Source.SERVER).await().documents.map { it.id }
    return coroutineScope {
      ids.map { keyId ->
        async {
          try {
            db.collection(COL_VIP_KEYS).document(keyId).get(Source.SERVER).await()
              .takeIf { it.exists() }
              ?.toObject(
                VipKeyRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
              )
          } catch (_: Exception) {
            null
          }
        }
      }.awaitAll().filterNotNull().filter { !it.deleted }
        .sortedByDescending { it.createdAt ?: it.redeemedAt ?: Timestamp(0, 0) }
    }
  }

  private suspend fun fetchAdminBlockedDevicesOnce(isGoogleAdmin: Boolean): List<BlockedDeviceRecord> {
    if (isGoogleAdmin) {
      val snap = db.collection(COL_BLOCKED_DEVICES).get(Source.SERVER).await()
      return snap.toObjects(
        BlockedDeviceRecord::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
      ).filter { it.blocked }
        .sortedByDescending { it.updatedAt ?: it.blockedAt ?: Timestamp(0, 0) }
    }
    // Merge Password-Admin catalog blocked devices + recent TAMPER_SHIELD bans
    val listToken = cachedOnlineSession?.listToken.orEmpty()
    val merged = LinkedHashMap<String, BlockedDeviceRecord>()
    if (HEX64_REGEX.matches(listToken)) {
      val ids = db.collection(COL_ADMIN_SPACES).document(listToken).collection("blocked")
        .get(Source.SERVER).await().documents.map { it.id }
      coroutineScope {
        ids.map { id ->
          async {
            try {
              db.collection(COL_BLOCKED_DEVICES).document(id).get(Source.SERVER).await()
                .takeIf { it.exists() }
                ?.toObject(
                  BlockedDeviceRecord::class.java,
                  DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            } catch (_: Exception) {
              null
            }
          }
        }.awaitAll().filterNotNull().filter { it.blocked }.forEach { rec ->
          merged[rec.deviceId.ifBlank { rec.id }] = rec
        }
      }
    }
    try {
      val recentBlockedSnap = db.collection(COL_BLOCKED_DEVICES)
        .orderBy("updatedAt", Query.Direction.DESCENDING)
        .limit(100)
        .get(Source.SERVER)
        .await()
      recentBlockedSnap.toObjects(
        BlockedDeviceRecord::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
      ).filter { it.blocked }.forEach { rec ->
        merged[rec.deviceId.ifBlank { rec.id }] = rec
      }
    } catch (_: Exception) {
    }
    return merged.values.sortedByDescending { it.updatedAt ?: it.blockedAt ?: Timestamp(0, 0) }
  }

  private suspend fun fetchAdminLockoutsOnce(isGoogleAdmin: Boolean): List<AdminLockoutRecord> {
    val query = if (isGoogleAdmin) {
      db.collection(COL_ADMIN_LOCKOUTS)
    } else {
      db.collection(COL_ADMIN_LOCKOUTS).limit(100)
    }
    val snap = query.get(Source.SERVER).await()
    return snap.toObjects(
      AdminLockoutRecord::class.java,
      DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
    ).sortedByDescending { it.lockedAt ?: it.lastAttemptAt ?: Timestamp(0, 0) }
  }

  suspend fun fetchAdminTamperAlertsOnce(isGoogleAdmin: Boolean = false): List<TamperAlertRecord> {
    return try {
      val query = if (isGoogleAdmin) {
        db.collection(COL_TAMPER_ALERTS).orderBy("createdAt", Query.Direction.DESCENDING).limit(100)
      } else {
        db.collection(COL_TAMPER_ALERTS).orderBy("createdAt", Query.Direction.DESCENDING).limit(80)
      }
      val snap = query.get(Source.SERVER).await()
      snap.toObjects(
        TamperAlertRecord::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
      ).sortedByDescending { it.createdAt ?: it.updatedAt ?: Timestamp(0, 0) }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      emptyList()
    }
  }

  suspend fun markTamperAlertRead(alertId: String): Result<Unit> {
    if (!HEX64_REGEX.matches(alertId)) {
      return Result.failure(IllegalArgumentException("Invalid alert ID."))
    }
    return try {
      val batch = db.batch()
      val payload = mutableMapOf<String, Any>(
        "read" to true,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      appendAdminOpIfNeeded(batch, "MARK_TAMPER_ALERT_READ", payload)
      batch.update(db.collection(COL_TAMPER_ALERTS).document(alertId), payload)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun deleteTamperAlert(alertId: String): Result<Unit> {
    if (!HEX64_REGEX.matches(alertId)) {
      return Result.failure(IllegalArgumentException("Invalid alert ID."))
    }
    return try {
      val isGoogle = checkIsGoogleAdmin()
      if (isGoogle) {
        db.collection(COL_TAMPER_ALERTS).document(alertId).delete().await()
      } else {
        val batch = db.batch()
        val payload = mutableMapOf<String, Any>(
          "read" to true,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        appendAdminOpIfNeeded(batch, "MARK_TAMPER_ALERT_READ", payload)
        batch.update(db.collection(COL_TAMPER_ALERTS).document(alertId), payload)
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun publishVipFreePost(
    enabled: Boolean,
    title: String,
    content: String,
    linkUrl: String,
  ): Result<Unit> {
    val cleanUrl = sanitizeHttpUrl(linkUrl)
    if (linkUrl.isNotBlank() && cleanUrl.isBlank()) {
      return Result.failure(IllegalArgumentException("Link URL must start with https:// or http://."))
    }
    val cleanTitle = title.trim().ifBlank { "vip key free" }.take(100)
    val cleanContent = content.trim().take(1000)
    val docPath = "$COL_APP_POSTS/vip_free"
    return try {
      val batch = db.batch()
      val payload = mutableMapOf<String, Any>(
        "enabled" to enabled,
        "title" to cleanTitle,
        "content" to cleanContent,
        "linkUrl" to cleanUrl,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      appendAdminOpIfNeeded(batch, "PUBLISH_POST", payload)
      batch.set(db.collection(COL_APP_POSTS).document("vip_free"), payload)
      batch.commit().await()
      vaultStore.saveVipFreePost(
        VipFreePostRecord(enabled = enabled, title = cleanTitle, content = cleanContent, linkUrl = cleanUrl),
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun createAdminVipKey(
    customKey: String,
    keyPrefix: String = "ARIYAN",
    durationHours: Int = 24,
    maxUsers: Int = 1,
    note: String = "",
  ): Result<String> {
    val normalized = customKey.trim().replace(' ', '-')
    val keyId = normalized.ifBlank { generateRandomVipKey(keyPrefix) }
    if (!KEY_REGEX.matches(keyId)) {
      return Result.failure(
        IllegalArgumentException("Key must be 4-64 characters using letters, numbers, '-' or '_'."),
      )
    }
    if (durationHours > 720) {
      return Result.failure(IllegalArgumentException("VIP key maximum limit is 30 days (720 hours)."))
    }
    val safeHours = durationHours.coerceIn(1, 720)
    val safeDays = ((safeHours + 23) / 24).coerceIn(1, 30)
    val safeMaxUsers = maxUsers.coerceIn(1, 10000)
    val docPath = "$COL_VIP_KEYS/$keyId"

    return try {
      val (vipSlotToken, vipVaultVersion) = resolveCurrentVipSlotMeta()
      val batch = db.batch()
      val payload = mutableMapOf<String, Any>(
        "active" to true,
        "deleted" to false,
        "durationDays" to safeDays,
        "durationHours" to safeHours.toLong(),
        "maxUsers" to safeMaxUsers,
        "usedCount" to 0,
        "note" to note.trim().take(160),
        "used" to false,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (HEX64_REGEX.matches(vipSlotToken) && vipVaultVersion >= 1L) {
        payload["vipSlotToken"] = vipSlotToken
        payload["vipVaultVersion"] = vipVaultVersion
      }
      appendAdminOpIfNeeded(batch, "CREATE_KEY", payload)
      batch.set(db.collection(COL_VIP_KEYS).document(keyId), payload)
      cachedOnlineSession?.listToken?.takeIf { HEX64_REGEX.matches(it) }?.let { token ->
        batch.set(
          db.collection(COL_ADMIN_SPACES).document(token).collection("keys").document(keyId),
          mapOf("keyId" to keyId, "createdAt" to FieldValue.serverTimestamp()),
        )
      }
      batch.commit().await()
      Result.success(keyId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun setAdminKeyActive(keyId: String, active: Boolean): Result<Unit> {
    val docPath = "$COL_VIP_KEYS/$keyId"
    return try {
      val batch = db.batch()
      val payload = mutableMapOf<String, Any>(
        "active" to active,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      appendAdminOpIfNeeded(batch, "UPDATE_KEY", payload)
      batch.update(db.collection(COL_VIP_KEYS).document(keyId), payload)
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun extendAdminVipKeyHours(keyId: String, extraHours: Int): Result<Long> {
    val safeExtra = extraHours.coerceIn(1, 720)
    val docPath = "$COL_VIP_KEYS/$keyId"
    return try {
      val keyRef = db.collection(COL_VIP_KEYS).document(keyId)
      val snap = keyRef.get(Source.SERVER).await()
      if (!snap.exists()) {
        return Result.failure(IllegalStateException("Key not found on server."))
      }
      val curDays = (snap.getLong("durationDays") ?: 1L).coerceIn(1L, 30L)
      val curHours = (snap.getLong("durationHours") ?: (curDays * 24L)).coerceIn(1L, 720L)
      if (curHours + safeExtra.toLong() > 720L) {
        return Result.failure(IllegalArgumentException("VIP key cannot exceed 30 days (720 hours)."))
      }
      val nextHours = (curHours + safeExtra.toLong()).coerceIn(1L, 720L)
      val nextDays = ((nextHours + 23L) / 24L).toInt().coerceIn(1, 30)

      val batch = db.batch()
      val payload = mutableMapOf<String, Any>(
        "durationDays" to nextDays,
        "durationHours" to nextHours,
        "active" to true,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      appendAdminOpIfNeeded(batch, "UPDATE_KEY", payload)
      batch.update(keyRef, payload)
      batch.commit().await()
      Result.success(nextHours)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun increaseAdminKeySlots(keyId: String, extraSlots: Int): Result<Int> {
    val safeExtra = extraSlots.coerceIn(1, 1000)
    val docPath = "$COL_VIP_KEYS/$keyId"
    return try {
      val keyRef = db.collection(COL_VIP_KEYS).document(keyId)
      val snap = keyRef.get(Source.SERVER).await()
      if (!snap.exists()) {
        return Result.failure(IllegalStateException("Key not found on server."))
      }
      val curMax = (snap.getLong("maxUsers") ?: 1L).toInt().coerceIn(1, 10000)
      val curUsed = (snap.getLong("usedCount") ?: 0L).toInt().coerceIn(0, 10000)
      val nextMax = (curMax + safeExtra).coerceIn(1, 10000)

      val batch = db.batch()
      val payload = mutableMapOf<String, Any>(
        "maxUsers" to nextMax,
        "used" to (curUsed >= nextMax),
        "active" to true,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      appendAdminOpIfNeeded(batch, "UPDATE_KEY", payload)
      batch.update(keyRef, payload)
      batch.commit().await()
      Result.success(nextMax)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteAdminKey(keyId: String): Result<Unit> {
    val docPath = "$COL_VIP_KEYS/$keyId"
    return try {
      val isGoogle = checkIsGoogleAdmin()
      val token = cachedOnlineSession?.listToken.orEmpty()
      val batch = db.batch()
      if (isGoogle) {
        batch.delete(db.collection(COL_VIP_KEYS).document(keyId))
      } else {
        val payload = mutableMapOf<String, Any>(
          "active" to false,
          "deleted" to true,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        appendAdminOpIfNeeded(batch, "DELETE_KEY", payload)
        batch.update(db.collection(COL_VIP_KEYS).document(keyId), payload)
      }
      if (HEX64_REGEX.matches(token)) {
        batch.delete(db.collection(COL_ADMIN_SPACES).document(token).collection("keys").document(keyId))
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun bulkCreateAdminVipKeys(
    count: Int = 5,
    keyPrefix: String = "ARIYAN",
    durationHours: Int = 24,
    maxUsers: Int = 1,
    note: String = "",
  ): Result<List<String>> {
    if (durationHours > 720) {
      return Result.failure(IllegalArgumentException("VIP key maximum limit is 30 days (720 hours)."))
    }
    val safeCount = count.coerceIn(1, 20)
    val safeHours = durationHours.coerceIn(1, 720)
    val safeDays = ((safeHours + 23) / 24).coerceIn(1, 30)
    val safeMaxUsers = maxUsers.coerceIn(1, 10000)
    val safeNote = note.trim().take(160)
    return try {
      val isGoogle = checkIsGoogleAdmin()
      val batch = db.batch()
      var sharedOpId: String? = null
      if (!isGoogle) {
        val session = cachedOnlineSession ?: throw IllegalStateException("Admin session required.")
        sharedOpId = randomHex64()
        batch.set(
          db.collection(COL_ADMIN_OPS).document(sharedOpId),
          mapOf(
            "opId" to sharedOpId,
            "sessionId" to session.sessionId,
            "action" to "CREATE_KEY",
            "createdAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      val (vipSlotToken, vipVaultVersion) = resolveCurrentVipSlotMeta()
      val token = cachedOnlineSession?.listToken.orEmpty()
      val created = mutableListOf<String>()
      repeat(safeCount) {
        val keyId = generateRandomVipKey(keyPrefix)
        created.add(keyId)
        val payload = mutableMapOf<String, Any>(
          "active" to true,
          "deleted" to false,
          "durationDays" to safeDays,
          "durationHours" to safeHours.toLong(),
          "maxUsers" to safeMaxUsers,
          "usedCount" to 0,
          "note" to safeNote,
          "used" to false,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (HEX64_REGEX.matches(vipSlotToken) && vipVaultVersion >= 1L) {
          payload["vipSlotToken"] = vipSlotToken
          payload["vipVaultVersion"] = vipVaultVersion
        }
        if (sharedOpId != null) {
          payload["lastOpId"] = sharedOpId
        }
        batch.set(db.collection(COL_VIP_KEYS).document(keyId), payload)
        if (HEX64_REGEX.matches(token)) {
          batch.set(
            db.collection(COL_ADMIN_SPACES).document(token).collection("keys").document(keyId),
            mapOf("keyId" to keyId, "createdAt" to FieldValue.serverTimestamp()),
          )
        }
      }
      batch.commit().await()
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "$COL_VIP_KEYS/bulk")
      Result.failure(e)
    }
  }

  suspend fun adminRevokeVipKey(keyId: String): Result<Unit> = setAdminKeyActive(keyId, active = false)

  suspend fun adminBlockDevice(
    targetDeviceId: String,
    targetDeviceName: String,
    reason: String = "Blocked by Admin",
  ): Result<Unit> {
    val blockPath = "$COL_BLOCKED_DEVICES/$targetDeviceId"
    return try {
      val cleanName = targetDeviceName.trim().ifBlank { "Android Device" }.take(120)
      val existingSnap = try {
        db.collection(COL_BLOCKED_DEVICES).document(targetDeviceId).get(Source.SERVER).await()
      } catch (_: Exception) {
        null
      }
      val batch = db.batch()
      val payload = mutableMapOf<String, Any>(
        "deviceId" to targetDeviceId,
        "deviceName" to cleanName,
        "reason" to reason.trim().ifBlank { "Blocked by Admin" }.take(200),
        "blocked" to true,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      appendAdminOpIfNeeded(batch, "BLOCK_DEVICE", payload)
      if (existingSnap != null && existingSnap.exists()) {
        batch.update(db.collection(COL_BLOCKED_DEVICES).document(targetDeviceId), payload)
      } else {
        payload["blockedAt"] = FieldValue.serverTimestamp()
        batch.set(db.collection(COL_BLOCKED_DEVICES).document(targetDeviceId), payload)
      }
      cachedOnlineSession?.listToken?.takeIf { HEX64_REGEX.matches(it) }?.let { token ->
        batch.set(
          db.collection(COL_ADMIN_SPACES).document(token).collection("blocked").document(targetDeviceId),
          mapOf("deviceId" to targetDeviceId, "createdAt" to FieldValue.serverTimestamp()),
        )
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, blockPath)
      Result.failure(e)
    }
  }

  suspend fun adminUnblockDevice(targetDeviceId: String): Result<Unit> {
    val blockPath = "$COL_BLOCKED_DEVICES/$targetDeviceId"
    return try {
      val isGoogle = checkIsGoogleAdmin()
      val token = cachedOnlineSession?.listToken.orEmpty()
      val batch = db.batch()
      if (isGoogle) {
        batch.delete(db.collection(COL_BLOCKED_DEVICES).document(targetDeviceId))
      } else {
        val payload = mutableMapOf<String, Any>(
          "blocked" to false,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        appendAdminOpIfNeeded(batch, "UNBLOCK_DEVICE", payload)
        batch.update(db.collection(COL_BLOCKED_DEVICES).document(targetDeviceId), payload)
      }
      if (HEX64_REGEX.matches(token)) {
        batch.delete(
          db.collection(COL_ADMIN_SPACES).document(token).collection("blocked").document(targetDeviceId),
        )
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, blockPath)
      Result.failure(e)
    }
  }

  suspend fun updateGlobalAppConfig(config: GlobalAppConfigRecord): Result<Unit> {
    val cleanUpdateUrl = sanitizeHttpUrl(config.forceUpdateUrl)
    if (config.forceUpdateUrl.isNotBlank() && cleanUpdateUrl.isBlank()) {
      return Result.failure(
        IllegalArgumentException("Force Update URL must start with https:// or http://."),
      )
    }
    val cleanSupportUrl = sanitizeHttpUrl(config.supportUrl)
    if (config.supportUrl.isNotBlank() && cleanSupportUrl.isBlank()) {
      return Result.failure(
        IllegalArgumentException("Support URL must start with https:// or http://."),
      )
    }
    val cleanChannelUrl = sanitizeHttpUrl(config.channelUrl)
    if (config.channelUrl.isNotBlank() && cleanChannelUrl.isBlank()) {
      return Result.failure(
        IllegalArgumentException("Channel URL must start with https:// or http://."),
      )
    }
    val validAccents = setOf("GOLD", "CYAN", "EMERALD", "CRIMSON")
    val safeAccent = config.bannerAccent.uppercase().takeIf { it in validAccents } ?: "GOLD"
    val validLighting = setOf("OFF", "SUBTLE", "STANDARD", "TURBO")
    val safeLighting = config.lightingMode.uppercase().takeIf { it in validLighting } ?: "STANDARD"
    val validSpacing = setOf("COMPACT", "NORMAL", "RELAXED")
    val safeSpacing = config.terminalLineSpacing.uppercase().takeIf { it in validSpacing } ?: "NORMAL"

    val existingCached = vaultStore.loadCachedGlobalConfig()
    val safeFreeVer = maxOf(config.freeVaultVersion, existingCached.freeVaultVersion).coerceAtLeast(0L)
    val safeVipVer = maxOf(config.vipVaultVersion, existingCached.vipVaultVersion).coerceAtLeast(0L)
    val safePinned = normalizePinnedCertHashesCsv(config.pinnedCertHashes)
    val safeVercelUrl = VercelApiClient.normalizeVercelEndpoint(config.vercelApiUrl)
    if (config.vercelApiUrl.isNotBlank() && safeVercelUrl.isBlank()) {
      return Result.failure(IllegalArgumentException("Vercel API URL must be a valid https:// host."))
    }

    val normalizedConfig = config.copy(
      maintenanceMessage = config.maintenanceMessage.trim().take(200),
      forceUpdateTitle = config.forceUpdateTitle.trim().take(80),
      announcement = config.announcement.trim().take(300),
      bannerAccent = safeAccent,
      forceUpdateUrl = cleanUpdateUrl,
      supportUrl = cleanSupportUrl,
      channelUrl = cleanChannelUrl,
      appTitleOverride = config.appTitleOverride.trim().take(40),
      appSubtitleOverride = config.appSubtitleOverride.trim().take(60),
      terminalFontSizeSp = config.terminalFontSizeSp.coerceIn(8, 16),
      maxTerminalLines = config.maxTerminalLines.coerceIn(60, 2000),
      terminalLineSpacing = safeSpacing,
      lightingMode = safeLighting,
      vipWelcomeNote = config.vipWelcomeNote.trim().take(160),
      macro1Label = config.macro1Label.trim().ifBlank { "Input 1" }.take(24),
      macro1Command = config.macro1Command.trim().ifBlank { "1" }.take(64),
      macro2Label = config.macro2Label.trim().ifBlank { "Input 2" }.take(24),
      macro2Command = config.macro2Command.trim().ifBlank { "2" }.take(64),
      freeVaultVersion = safeFreeVer,
      vipVaultVersion = safeVipVer,
      pinnedCertHashes = safePinned,
      vercelApiUrl = safeVercelUrl,
      vercelCertPins = config.vercelCertPins.trim().take(500),
      vercelHmacKey = config.vercelHmacKey.trim().take(128),
      vercelRequestPass = config.vercelRequestPass.trim().take(128),
      minAppVersionCode = config.minAppVersionCode.coerceAtLeast(5),
    )

    val docPath = "$COL_APP_CONFIG/global"
    return try {
      val batch = db.batch()
      val payload = buildConfigPayloadMap(normalizedConfig)
      appendAdminOpIfNeeded(batch, "UPDATE_CONFIG", payload)
      batch.set(db.collection(COL_APP_CONFIG).document("global"), payload)
      batch.commit().await()
      vaultStore.saveGlobalConfig(normalizedConfig)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  private fun buildConfigPayloadMap(normalizedConfig: GlobalAppConfigRecord): MutableMap<String, Any> {
    return mutableMapOf(
      "maintenanceMode" to normalizedConfig.maintenanceMode,
      "maintenanceMessage" to normalizedConfig.maintenanceMessage,
      "vipOnlyLaunch" to normalizedConfig.vipOnlyLaunch,
      "terminalInputLocked" to normalizedConfig.terminalInputLocked,
      "blockNewRedemptions" to normalizedConfig.blockNewRedemptions,
      "allowDismissUpdate" to normalizedConfig.allowDismissUpdate,
      "forceUpdateTitle" to normalizedConfig.forceUpdateTitle,
      "announcement" to normalizedConfig.announcement,
      "bannerAccent" to normalizedConfig.bannerAccent,
      "forceUpdateUrl" to normalizedConfig.forceUpdateUrl,
      "supportUrl" to normalizedConfig.supportUrl,
      "channelUrl" to normalizedConfig.channelUrl,
      "appTitleOverride" to normalizedConfig.appTitleOverride,
      "appSubtitleOverride" to normalizedConfig.appSubtitleOverride,
      "terminalFontSizeSp" to normalizedConfig.terminalFontSizeSp,
      "maxTerminalLines" to normalizedConfig.maxTerminalLines,
      "autoClearTopLogs" to normalizedConfig.autoClearTopLogs,
      "terminalLineSpacing" to normalizedConfig.terminalLineSpacing,
      "showLineNumbers" to normalizedConfig.showLineNumbers,
      "terminalWordWrap" to normalizedConfig.terminalWordWrap,
      "showCopyLogBtn" to normalizedConfig.showCopyLogBtn,
      "confirmDeleteAccount" to normalizedConfig.confirmDeleteAccount,
      "lightingMode" to normalizedConfig.lightingMode,
      "vipWingsEnabled" to normalizedConfig.vipWingsEnabled,
      "vipWelcomeNote" to normalizedConfig.vipWelcomeNote,
      "macro1Label" to normalizedConfig.macro1Label,
      "macro1Command" to normalizedConfig.macro1Command,
      "macro2Label" to normalizedConfig.macro2Label,
      "macro2Command" to normalizedConfig.macro2Command,
      "showLiveCounter" to normalizedConfig.showLiveCounter,
      "allowFloatingWindow" to normalizedConfig.allowFloatingWindow,
      "showQuickMacros" to normalizedConfig.showQuickMacros,
      "showDeleteAccountBtn" to normalizedConfig.showDeleteAccountBtn,
      "autoScrollTerminal" to normalizedConfig.autoScrollTerminal,
      "autoClearOnRestart" to normalizedConfig.autoClearOnRestart,
      "compactHeaderMode" to normalizedConfig.compactHeaderMode,
      "freeVaultVersion" to normalizedConfig.freeVaultVersion,
      "vipVaultVersion" to normalizedConfig.vipVaultVersion,
      "pinnedCertHashes" to normalizePinnedCertHashesCsv(normalizedConfig.pinnedCertHashes),
      "vercelApiUrl" to normalizedConfig.vercelApiUrl,
      "vercelCertPins" to normalizedConfig.vercelCertPins,
      "vercelHmacKey" to normalizedConfig.vercelHmacKey,
      "vercelRequestPass" to normalizedConfig.vercelRequestPass,
      "minAppVersionCode" to normalizedConfig.minAppVersionCode,
      "updatedAt" to FieldValue.serverTimestamp(),
    )
  }

  suspend fun resetGlobalAppConfigToDefaults(): Result<Unit> {
    val cur = loadCachedGlobalConfig()
    return updateGlobalAppConfig(
      GlobalAppConfigRecord(
        freeVaultVersion = cur.freeVaultVersion,
        vipVaultVersion = cur.vipVaultVersion,
        pinnedCertHashes = cur.pinnedCertHashes,
        vercelApiUrl = cur.vercelApiUrl,
        vercelCertPins = cur.vercelCertPins,
        vercelHmacKey = cur.vercelHmacKey,
        vercelRequestPass = cur.vercelRequestPass,
        minAppVersionCode = cur.minAppVersionCode,
      ),
    )
  }

  suspend fun updatePinnedCertHashes(
    rawCsv: String,
    currentConfig: GlobalAppConfigRecord,
  ): Result<GlobalAppConfigRecord> {
    val cleanPinned = normalizePinnedCertHashesCsv(rawCsv)
    if (rawCsv.trim().isNotEmpty() && cleanPinned.isEmpty()) {
      return Result.failure(IllegalArgumentException("Invalid SHA-256 certificate hash format."))
    }
    val updated = currentConfig.copy(pinnedCertHashes = cleanPinned)
    return updateGlobalAppConfig(updated).map { loadCachedGlobalConfig() }
  }

  // --- Runtime Archive Secret Vault (Admin Managed + Hardware Sealed On-Device) ---

  private suspend fun resolveEffectiveAdminListToken(): String {
    cachedOnlineSession?.listToken?.takeIf { HEX64_REGEX.matches(it) }?.let { return it }
    if (!checkIsGoogleAdmin()) return ""
    return try {
      val credSnap = db.collection(COL_ADMIN_VAULT).document("credentials").get(Source.SERVER).await()
      credSnap.getString("listToken").orEmpty().takeIf { HEX64_REGEX.matches(it) }.orEmpty()
    } catch (_: Exception) {
      ""
    }
  }

  private suspend fun fetchAdminVaultSecretsDoc(listToken: String, isGoogle: Boolean): DocumentSnapshot? {
    if (HEX64_REGEX.matches(listToken)) {
      try {
        val snap = db.collection(COL_ADMIN_SPACES).document(listToken)
          .collection("vault").document("secrets")
          .get(Source.SERVER).await()
        if (snap.exists()) return snap
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
      }
    }
    if (isGoogle) {
      try {
        val snap = db.collection(COL_ADMIN_VAULT).document("runtime_secrets")
          .get(Source.SERVER).await()
        if (snap.exists()) return snap
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
      }
    }
    return null
  }

  private suspend fun resolveCurrentVipSlotMeta(): Pair<String, Long> {
    val isGoogle = checkIsGoogleAdmin()
    val listToken = resolveEffectiveAdminListToken()
    val doc = fetchAdminVaultSecretsDoc(listToken, isGoogle) ?: return "" to 0L
    val slotToken = doc.getString("vipSlotToken").orEmpty().takeIf { HEX64_REGEX.matches(it) }.orEmpty()
    val vipVer = (doc.getLong("vipVaultVersion") ?: 0L).coerceAtLeast(0L)
    return slotToken to vipVer
  }

  suspend fun loadAdminRuntimeVaultSecrets(): Result<AdminVaultSecretsStatus> {
    if (!IntegrityGuard.verifyOrExit(appContext)) {
      return Result.failure(SecurityException("Integrity verification failed."))
    }
    return try {
      val isGoogle = checkIsGoogleAdmin()
      val listToken = resolveEffectiveAdminListToken()
      val cfg = try {
        fetchGlobalConfigOnce(force = true)
      } catch (_: Exception) {
        loadCachedGlobalConfig()
      }
      val secSnap = fetchAdminVaultSecretsDoc(listToken, isGoogle)
      if (secSnap == null || !secSnap.exists()) {
        return Result.success(
          AdminVaultSecretsStatus(
            freeVaultVersion = cfg.freeVaultVersion,
            vipVaultVersion = cfg.vipVaultVersion,
          ),
        )
      }
      val freeEnc = secSnap.getString("freeEnc").orEmpty()
      val vipEnc = secSnap.getString("vipEnc").orEmpty()
      val vipSlotToken = secSnap.getString("vipSlotToken").orEmpty()
      val docFreeVer = (secSnap.getLong("freeVaultVersion") ?: cfg.freeVaultVersion).coerceAtLeast(0L)
      val docVipVer = (secSnap.getLong("vipVaultVersion") ?: cfg.vipVaultVersion).coerceAtLeast(0L)

      val freePlain = if (freeEnc.isNotBlank() && docFreeVer >= 1L) {
        RuntimeVault.unsealArchiveSecretFromServer(appContext, "free_slot", "ADMIN_FREE", docFreeVer, freeEnc).orEmpty()
      } else {
        ""
      }
      val vipPlain = if (vipEnc.isNotBlank() && docVipVer >= 1L) {
        RuntimeVault.unsealArchiveSecretFromServer(appContext, "vip_admin", "ADMIN_VIP", docVipVer, vipEnc).orEmpty()
      } else {
        ""
      }
      Result.success(
        AdminVaultSecretsStatus(
          hasFreePassword = freePlain.isNotEmpty(),
          hasVipPassword = vipPlain.isNotEmpty(),
          freePassword = freePlain,
          vipPassword = vipPlain,
          vipSlotToken = vipSlotToken,
          freeVaultVersion = maxOf(cfg.freeVaultVersion, docFreeVer),
          vipVaultVersion = maxOf(cfg.vipVaultVersion, docVipVer),
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private fun hasActiveAdminSessionFast(): Boolean {
    if (cachedOnlineSession != null) return true
    val user = auth.currentUser ?: return false
    val email = user.email?.takeIf { it.isNotBlank() }
      ?: user.providerData.firstOrNull { !it.email.isNullOrBlank() }?.email.orEmpty()
    return email.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
  }

  fun saveAdminVercelDraft(draft: VercelAdminSecrets) {
    if (!hasActiveAdminSessionFast()) return
    val devId = computeDeviceShieldId(appContext)
    vaultStore.saveAdminVercelDraft(devId, draft)
  }

  fun clearAdminVercelDraft() {
    vaultStore.clearAdminVercelDraft()
  }

  fun resolveBuiltinGatewayCredentials(): VercelAdminSecrets? {
    val projectId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
    val dbId = runCatching { appContext.getString(R.string.firestore_database_id) }.getOrDefault("(default)")
    val creds = RuntimeVault.resolveBuiltinGatewaySecrets(
      context = appContext,
      firebaseProjectId = projectId,
      firestoreDbId = dbId,
      adminEmail = ADMIN_EMAIL,
    ) ?: return null
    return VercelAdminSecrets(
      hmacSecret = creds.hmacSecret,
      requestPass = creds.requestPass,
      adminSecret = creds.adminSecret,
      masterKey = creds.masterKey,
      usingBuiltinPassport = true,
    )
  }

  fun resetVercelToBuiltinPassport(currentUrl: String = ""): VercelAdminSecrets? {
    val builtin = resolveBuiltinGatewayCredentials() ?: return null
    val currentDraft = if (hasActiveAdminSessionFast()) {
      vaultStore.loadAdminVercelDraft(computeDeviceShieldId(appContext))
    } else {
      null
    }
    val next = builtin.copy(
      endpointUrl = currentUrl.trim().ifBlank { currentDraft?.endpointUrl.orEmpty() },
      certPinsCsv = currentDraft?.certPinsCsv.orEmpty(),
      usingBuiltinPassport = true,
    )
    if (hasActiveAdminSessionFast()) {
      vaultStore.saveAdminVercelDraft(computeDeviceShieldId(appContext), next)
    }
    return next
  }

  suspend fun loadVercelAdminSecrets(): VercelAdminSecrets {
    val cfg = try {
      fetchGlobalConfigOnce(force = false)
    } catch (_: Exception) {
      loadCachedGlobalConfig()
    }
    val devId = computeDeviceShieldId(appContext)
    val isGoogle = checkIsGoogleAdmin()
    val listToken = resolveEffectiveAdminListToken()
    val isAdminNow = isGoogle || HEX64_REGEX.matches(listToken)
    val localDraft = if (isAdminNow) vaultStore.loadAdminVercelDraft(devId) else null
    val builtin = if (isAdminNow) resolveBuiltinGatewayCredentials() else null
    var adminSecretPlain = ""
    val snap = try {
      if (HEX64_REGEX.matches(listToken)) {
        db.collection(COL_ADMIN_SPACES).document(listToken).collection("vault").document("vercel")
          .get(Source.SERVER).await().takeIf { it.exists() }
      } else {
        null
      } ?: if (isGoogle) {
        db.collection(COL_ADMIN_VAULT).document("vercel_admin").get(Source.SERVER).await().takeIf { it.exists() }
      } else {
        null
      }
    } catch (_: Exception) {
      null
    }
    if (snap != null) {
      val enc = snap.getString("adminSecretEnc").orEmpty()
      val ver = (snap.getLong("secretVersion") ?: 1L).coerceAtLeast(1L)
      if (enc.isNotBlank()) {
        adminSecretPlain = RuntimeVault.unsealArchiveSecretFromServer(
          context = appContext,
          slotId = "vercel_admin",
          kind = "VERCEL_ADMIN",
          vaultVersion = ver,
          encryptedBlobB64 = enc,
        ).orEmpty()
      }
    }

    val resolvedUrl = cfg.vercelApiUrl.ifBlank { localDraft?.endpointUrl.orEmpty() }
    val hasVerifiedRemote = cfg.vercelApiUrl.isNotBlank() && cfg.vercelCertPins.isNotBlank()
    val matchesBuiltinRemote = !hasVerifiedRemote ||
      (builtin != null && cfg.vercelHmacKey == builtin.hmacSecret && cfg.vercelRequestPass == builtin.requestPass)

    val useBuiltin = builtin != null &&
      (localDraft == null || localDraft.usingBuiltinPassport) &&
      matchesBuiltinRemote

    val merged = if (useBuiltin && builtin != null) {
      VercelAdminSecrets(
        endpointUrl = resolvedUrl,
        certPinsCsv = cfg.vercelCertPins.ifBlank { localDraft?.certPinsCsv.orEmpty() },
        hmacSecret = builtin.hmacSecret,
        requestPass = builtin.requestPass,
        adminSecret = builtin.adminSecret,
        masterKey = builtin.masterKey,
        usingBuiltinPassport = true,
      )
    } else {
      val fallbackHmac = builtin?.hmacSecret ?: VercelApiGenerator.generateHexSecret(32)
      val fallbackReq = builtin?.requestPass ?: VercelApiGenerator.generateStrongPasscode(20)
      val fallbackAdmin = builtin?.adminSecret ?: VercelApiGenerator.generateStrongPasscode(22)
      val fallbackMaster = builtin?.masterKey ?: VercelApiGenerator.generateHexSecret(32)
      VercelAdminSecrets(
        endpointUrl = resolvedUrl,
        certPinsCsv = cfg.vercelCertPins.ifBlank { localDraft?.certPinsCsv.orEmpty() },
        hmacSecret = cfg.vercelHmacKey.ifBlank { localDraft?.hmacSecret.orEmpty().ifBlank { fallbackHmac } },
        requestPass = cfg.vercelRequestPass.ifBlank { localDraft?.requestPass.orEmpty().ifBlank { fallbackReq } },
        adminSecret = adminSecretPlain.ifBlank { localDraft?.adminSecret.orEmpty().ifBlank { fallbackAdmin } },
        masterKey = localDraft?.masterKey.orEmpty().ifBlank { fallbackMaster },
        usingBuiltinPassport = false,
      )
    }
    if (isAdminNow) {
      vaultStore.saveAdminVercelDraft(devId, merged)
    }
    return merged
  }

  suspend fun saveVerifiedVercelConfig(
    normalizedUrl: String,
    certPinsCsv: String,
    hmacSecret: String,
    requestPass: String,
    adminSecret: String,
    currentConfig: GlobalAppConfigRecord,
  ): Result<GlobalAppConfigRecord> {
    if (!IntegrityGuard.verifyOrExit(appContext)) {
      return Result.failure(SecurityException("Integrity verification failed."))
    }
    val isGoogle = checkIsGoogleAdmin()
    val listToken = resolveEffectiveAdminListToken()
    if (!isGoogle && !HEX64_REGEX.matches(listToken)) {
      return Result.failure(IllegalStateException("Admin session required."))
    }
    val updated = currentConfig.copy(
      vercelApiUrl = normalizedUrl.trim(),
      vercelCertPins = certPinsCsv.trim(),
      vercelHmacKey = hmacSecret.trim(),
      vercelRequestPass = requestPass.trim(),
      minAppVersionCode = 5,
    )
    val configRes = updateGlobalAppConfig(updated)
    if (configRes.isFailure) {
      return Result.failure(configRes.exceptionOrNull() ?: IllegalStateException("Failed to save global config."))
    }
    val cleanAdmin = adminSecret.trim()
    if (cleanAdmin.isNotBlank()) {
      val sealedAdmin = RuntimeVault.sealArchiveSecretForServer(
        context = appContext,
        slotId = "vercel_admin",
        kind = "VERCEL_ADMIN",
        vaultVersion = 1L,
        plaintextSecret = cleanAdmin,
      )
      if (!sealedAdmin.isNullOrBlank()) {
        val batch = db.batch()
        val payload = mapOf(
          "adminSecretEnc" to sealedAdmin,
          "secretVersion" to 1L,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (HEX64_REGEX.matches(listToken)) {
          batch.set(
            db.collection(COL_ADMIN_SPACES).document(listToken).collection("vault").document("vercel"),
            payload,
          )
        }
        if (isGoogle) {
          batch.set(db.collection(COL_ADMIN_VAULT).document("vercel_admin"), payload)
        }
        runCatching { batch.commit().await() }
      }
    }
    return Result.success(loadCachedGlobalConfig())
  }

  suspend fun saveAdminRuntimeVaultPasswords(
    freePassword: String,
    vipPassword: String,
    currentConfig: GlobalAppConfigRecord,
    vercelAdminSecret: String = "",
  ): Result<AdminVaultSecretsStatus> {
    if (!IntegrityGuard.verifyOrExit(appContext)) {
      return Result.failure(SecurityException("Integrity verification failed."))
    }
    val cleanFree = freePassword.trim()
    val cleanVip = vipPassword.trim()
    if (cleanFree.isEmpty() || cleanVip.isEmpty()) {
      return Result.failure(IllegalArgumentException("Both File 1 (Free) and File 2 (VIP) passwords are required."))
    }
    if (cleanFree.length > 256 || cleanVip.length > 256) {
      return Result.failure(IllegalArgumentException("Archive passwords must be 256 characters or less."))
    }

    return try {
      val isGoogle = checkIsGoogleAdmin()
      val listToken = resolveEffectiveAdminListToken()
      if (!isGoogle && !HEX64_REGEX.matches(listToken)) {
        return Result.failure(IllegalStateException("Admin session required."))
      }

      val latestCfg = try {
        fetchGlobalConfigOnce(force = true)
      } catch (_: Exception) {
        currentConfig
      }
      val existingSecretsSnap = fetchAdminVaultSecretsDoc(listToken, isGoogle)
      val oldVipSlotToken = existingSecretsSnap?.getString("vipSlotToken").orEmpty()
      val existingFreeVer = (existingSecretsSnap?.getLong("freeVaultVersion") ?: 0L).coerceAtLeast(0L)
      val existingVipVer = (existingSecretsSnap?.getLong("vipVaultVersion") ?: 0L).coerceAtLeast(0L)

      val nextFreeVer = maxOf(latestCfg.freeVaultVersion, existingFreeVer) + 1L
      val nextVipVer = maxOf(latestCfg.vipVaultVersion, existingVipVer) + 1L
      val newVipToken = randomHex64()

      // If Vercel API is verified & adminSecret available, seal secrets using Vercel server-only ARIYAN_VAULT_MASTER_KEY
      var sealedByVercel = false
      var vercelSealedBlob = ""
      val resolvedAdminSecret = vercelAdminSecret.trim().ifBlank { loadVercelAdminSecrets().adminSecret }
      val effectiveVercelUrl = currentConfig.vercelApiUrl.ifBlank { latestCfg.vercelApiUrl }
      val effectiveVercelPins = currentConfig.vercelCertPins.ifBlank { latestCfg.vercelCertPins }
      val effectiveVercelHmac = currentConfig.vercelHmacKey.ifBlank { latestCfg.vercelHmacKey }
      if (effectiveVercelUrl.isNotBlank() && effectiveVercelHmac.isNotBlank() && resolvedAdminSecret.isNotBlank()) {
        val sealRes = VercelApiClient.sealVaultViaVercel(
          rawUrl = effectiveVercelUrl,
          certPinsCsv = effectiveVercelPins,
          hmacSecret = effectiveVercelHmac,
          adminSecret = resolvedAdminSecret,
          freePass = cleanFree,
          vipPass = cleanVip,
          vaultVersion = nextVipVer,
        )
        if (!sealRes.ok) {
          return Result.failure(IllegalStateException("Vercel vault sync failed: ${sealRes.message}"))
        }
        sealedByVercel = true
        vercelSealedBlob = sealRes.sealedVaultBlob
      }

      val sealedFreeSlot = RuntimeVault.sealArchiveSecretForServer(
        context = appContext,
        slotId = "free_slot",
        kind = "FREE",
        vaultVersion = nextFreeVer,
        plaintextSecret = cleanFree,
      ) ?: return Result.failure(SecurityException("Failed to seal Free vault slot."))

      val sealedVipSlot = RuntimeVault.sealArchiveSecretForServer(
        context = appContext,
        slotId = newVipToken,
        kind = "VIP",
        vaultVersion = nextVipVer,
        plaintextSecret = cleanVip,
      ) ?: return Result.failure(SecurityException("Failed to seal VIP vault slot."))

      val sealedAdminFree = RuntimeVault.sealArchiveSecretForServer(
        context = appContext,
        slotId = "free_slot",
        kind = "ADMIN_FREE",
        vaultVersion = nextFreeVer,
        plaintextSecret = cleanFree,
      ) ?: return Result.failure(SecurityException("Failed to seal Admin Free copy."))

      val sealedAdminVip = RuntimeVault.sealArchiveSecretForServer(
        context = appContext,
        slotId = "vip_admin",
        kind = "ADMIN_VIP",
        vaultVersion = nextVipVer,
        plaintextSecret = cleanVip,
      ) ?: return Result.failure(SecurityException("Failed to seal Admin VIP copy."))

      val nextCfg = latestCfg.copy(
        freeVaultVersion = nextFreeVer,
        vipVaultVersion = nextVipVer,
        pinnedCertHashes = normalizePinnedCertHashesCsv(
          currentConfig.pinnedCertHashes.ifBlank { latestCfg.pinnedCertHashes },
        ),
        vercelApiUrl = effectiveVercelUrl,
        vercelCertPins = effectiveVercelPins,
        vercelHmacKey = effectiveVercelHmac,
        vercelRequestPass = currentConfig.vercelRequestPass.ifBlank { latestCfg.vercelRequestPass },
      )

      val batch = db.batch()
      var sharedOpId: String? = null
      if (!isGoogle) {
        val session = cachedOnlineSession ?: return Result.failure(IllegalStateException("Admin session required."))
        sharedOpId = randomHex64()
        batch.set(
          db.collection(COL_ADMIN_OPS).document(sharedOpId),
          mapOf(
            "opId" to sharedOpId,
            "sessionId" to session.sessionId,
            "action" to "UPDATE_RUNTIME_VAULT",
            "createdAt" to FieldValue.serverTimestamp(),
          ),
        )
      }

      val freeSlotPayload = mutableMapOf<String, Any>(
        "slotId" to "free_slot",
        "kind" to "FREE",
        "encryptedBlob" to sealedFreeSlot,
        "vaultVersion" to nextFreeVer,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (sharedOpId != null) freeSlotPayload["lastOpId"] = sharedOpId
      batch.set(db.collection(COL_RUNTIME_VAULT).document("free_slot"), freeSlotPayload)

      val vipSlotPayload = mutableMapOf<String, Any>(
        "slotId" to newVipToken,
        "kind" to "VIP",
        "encryptedBlob" to sealedVipSlot,
        "vaultVersion" to nextVipVer,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (sharedOpId != null) vipSlotPayload["lastOpId"] = sharedOpId
      batch.set(db.collection(COL_RUNTIME_VAULT).document(newVipToken), vipSlotPayload)

      if (HEX64_REGEX.matches(oldVipSlotToken) && oldVipSlotToken != newVipToken) {
        batch.delete(db.collection(COL_RUNTIME_VAULT).document(oldVipSlotToken))
      }

      if (sealedByVercel && vercelSealedBlob.isNotBlank()) {
        val vercelVaultPayload = mutableMapOf<String, Any>(
          "sealedVaultBlob" to vercelSealedBlob,
          "vaultVersion" to nextVipVer,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (sharedOpId != null) vercelVaultPayload["lastOpId"] = sharedOpId
        batch.set(db.collection(COL_VERCEL_VAULT).document("secrets"), vercelVaultPayload)
      }

      val cfgPayload = buildConfigPayloadMap(nextCfg)
      if (sharedOpId != null) cfgPayload["lastOpId"] = sharedOpId
      batch.set(db.collection(COL_APP_CONFIG).document("global"), cfgPayload)

      val adminSecretsPayload = mapOf(
        "freeEnc" to sealedAdminFree,
        "vipEnc" to sealedAdminVip,
        "vipSlotToken" to newVipToken,
        "freeVaultVersion" to nextFreeVer,
        "vipVaultVersion" to nextVipVer,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (HEX64_REGEX.matches(listToken)) {
        batch.set(
          db.collection(COL_ADMIN_SPACES).document(listToken).collection("vault").document("secrets"),
          adminSecretsPayload,
        )
      }
      if (isGoogle) {
        batch.set(
          db.collection(COL_ADMIN_VAULT).document("runtime_secrets"),
          adminSecretsPayload,
        )
      }

      batch.commit().await()
      vaultStore.saveGlobalConfig(nextCfg)

      val activeKeys = try {
        fetchAdminVipKeysOnce(isGoogle).filter { !it.deleted }
      } catch (_: Exception) {
        emptyList()
      }
      if (activeKeys.isNotEmpty()) {
        val chunks = activeKeys.chunked(400)
        chunks.forEach { chunk ->
          val kBatch = db.batch()
          var chunkOpId: String? = null
          if (!isGoogle) {
            val session = cachedOnlineSession ?: return@forEach
            chunkOpId = randomHex64()
            kBatch.set(
              db.collection(COL_ADMIN_OPS).document(chunkOpId),
              mapOf(
                "opId" to chunkOpId,
                "sessionId" to session.sessionId,
                "action" to "UPDATE_RUNTIME_VAULT",
                "createdAt" to FieldValue.serverTimestamp(),
              ),
            )
          }
          chunk.forEach { keyRec ->
            val keyUpdate = mutableMapOf<String, Any>(
              "vipSlotToken" to newVipToken,
              "vipVaultVersion" to nextVipVer,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (chunkOpId != null) keyUpdate["lastOpId"] = chunkOpId
            kBatch.update(db.collection(COL_VIP_KEYS).document(keyRec.id), keyUpdate)
          }
          kBatch.commit().await()
        }
      }

      invalidateRamVaultSecretCache()
      val status = AdminVaultSecretsStatus(
        hasFreePassword = true,
        hasVipPassword = true,
        freePassword = cleanFree,
        vipPassword = cleanVip,
        vipSlotToken = newVipToken,
        freeVaultVersion = nextFreeVer,
        vipVaultVersion = nextVipVer,
        sealedByVercel = sealedByVercel,
      )
      Result.success(status)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "$COL_RUNTIME_VAULT/vault")
      Result.failure(e)
    }
  }

  suspend fun resolveRuntimeArchiveSecret(
    isVip: Boolean,
    deviceId: String,
    deviceName: String,
  ): RuntimeSecretResolution {
    if (!IntegrityGuard.verifyOrExit(appContext)) {
      return RuntimeSecretResolution.SecurityBlocked("Integrity verification failed.")
    }
    vaultStore.purgeDeviceArchivePasswordCaches()

    // Authoritative server check on every runtime start so clean APK reinstalls of banned phones stay blocked
    val serverBan = checkBlockedDeviceRecordOnce(deviceId, force = true)
    if (serverBan != null && serverBan.blocked && !checkIsAdmin()) {
      val reason = serverBan.reason.ifBlank { "This device is blocked by Admin." }
      if (serverBan.source == "TAMPER_SHIELD") {
        IntegrityGuard.triggerServerBanLock(appContext, reason)
      }
      return RuntimeSecretResolution.SecurityBlocked(reason)
    }

    val config = try {
      fetchGlobalConfigOnce(force = false)
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      loadCachedGlobalConfig()
    }

    if (!IntegrityGuard.verifyPinnedSignature(appContext, config.pinnedCertHashes)) {
      IntegrityGuard.triggerPermanentCrackBlock(appContext, "Unauthorized APK signature detected.")
      return RuntimeSecretResolution.SecurityBlocked("Unauthorized APK signature detected.")
    }

    val (armedUrl, armedPins) = vaultStore.loadArmedVercelEndpoint()
    val effectiveVercelUrl = config.vercelApiUrl.ifBlank { armedUrl }.trim()
    val effectiveVercelPins = config.vercelCertPins.ifBlank { armedPins }.trim()
    val builtinCreds = resolveBuiltinGatewayCredentials()
    val effectiveHmac = config.vercelHmacKey.ifBlank { builtinCreds?.hmacSecret.orEmpty() }
    val effectiveReqPass = config.vercelRequestPass.ifBlank { builtinCreds?.requestPass.orEmpty() }

    val nowElapsed = SystemClock.elapsedRealtime()
    val ramEntry = ramVaultSecretCache

    var vipKeyForUnlock = ""
    if (isVip) {
      val verifyResult = verifyVipAccessOnlineOnce(deviceId, deviceName, forceBlockedCheck = false)
      val verified = verifyResult.getOrElse {
        return RuntimeSecretResolution.Missing("Internet connection required to verify VIP license.")
      }
      if (!verified.vipActive || verified.isBlocked) {
        invalidateRamVaultSecretCache()
        vaultStore.clearVipGrant()
        return RuntimeSecretResolution.SecurityBlocked(
          if (verified.isBlocked) "This device is blocked by Admin." else "VIP session expired or disabled by Admin.",
        )
      }
      vipKeyForUnlock = verified.activeKey
    }

    val certSha = IntegrityGuard.getSigningCertSha256(appContext)
    val appVer = BuildConfig.VERSION_NAME.ifBlank { "5.0" }.take(24)

    // Mandatory Fail-Closed Vercel Pre-Run Verification (tracks users, persistent device ID, cracks & bans)
    if (effectiveVercelUrl.isNotBlank() && effectiveVercelPins.isNotBlank()) {
      val gateRes = VercelApiClient.verifyPreRun(
        rawUrl = effectiveVercelUrl,
        certPinsCsv = effectiveVercelPins,
        hmacSecret = effectiveHmac,
        requestPass = effectiveReqPass,
        deviceId = deviceId,
        deviceName = deviceName,
        mode = if (isVip) "VIP" else "FREE",
        vipKeyId = vipKeyForUnlock,
        apkCertSha256 = certSha,
        appVersion = appVer,
      )
      if (gateRes.blocked) {
        vaultStore.saveBlockedStatus(true, gateRes.message)
        IntegrityGuard.triggerServerBanLock(appContext, gateRes.message)
        return RuntimeSecretResolution.SecurityBlocked(gateRes.message)
      }
      if (!gateRes.ok) {
        return RuntimeSecretResolution.Missing(gateRes.message)
      }
    }

    // If Admin uses passwordless .a9xbd cloaked files or unencrypted GitHub repo, proceed immediately after verification
    val needsVaultPassword = if (isVip) config.vipVaultVersion > 0L else config.freeVaultVersion > 0L
    if (!needsVaultPassword) {
      return RuntimeSecretResolution.Passwordless
    }

    // Primary V5 Path: Offload unlock & password decryption onto Admin's verified Vercel Serverless API
    if (effectiveVercelUrl.isNotBlank() && effectiveVercelPins.isNotBlank() && effectiveHmac.isNotBlank()) {
      if (
        ramEntry != null &&
        ramEntry.isVip == isVip &&
        ramEntry.deviceId == deviceId &&
        (!isVip || ramEntry.keyId == vipKeyForUnlock) &&
        (nowElapsed - ramEntry.fetchedAtElapsedMs) in 0L..RAM_SECRET_TTL_MS &&
        ramEntry.vaultVersion >= (if (isVip) config.vipVaultVersion else config.freeVaultVersion)
      ) {
        return RuntimeSecretResolution.Success(ramEntry.secret)
      }

      val modeStr = if (isVip) "VIP" else "FREE"
      val tsHint = System.currentTimeMillis()
      val nonceHint = VercelApiClient.generateNonceHex()
      val integrity = PlayIntegrityHelper.requestIntegrityAttestation(
        context = appContext,
        deviceId = deviceId,
        mode = modeStr,
        timestampMs = tsHint,
        nonceHex = nonceHint,
      )
      val sealedVaultBlob = try {
        val snap = db.collection(COL_VERCEL_VAULT).document("secrets").get(Source.SERVER).await()
        snap.getString("sealedVaultBlob").orEmpty()
      } catch (_: Exception) {
        ""
      }

      val unlock = VercelApiClient.requestRuntimeUnlock(
        rawUrl = effectiveVercelUrl,
        certPinsCsv = effectiveVercelPins,
        hmacSecret = effectiveHmac,
        requestPass = effectiveReqPass,
        deviceId = deviceId,
        deviceName = deviceName,
        mode = modeStr,
        vipKeyId = vipKeyForUnlock,
        apkCertSha256 = certSha,
        integrityToken = integrity.token,
        sealedVaultBlob = sealedVaultBlob,
      )
      if (unlock.deviceBlocked) {
        IntegrityGuard.triggerServerBanLock(appContext, unlock.message)
        return RuntimeSecretResolution.SecurityBlocked(unlock.message)
      }
      if (!unlock.ok && (unlock.errorCode == "VAULT_EMPTY" || unlock.errorCode == "SECRET_MISSING")) {
        return RuntimeSecretResolution.Passwordless
      }
      if (!unlock.ok || unlock.secret.isEmpty()) {
        return RuntimeSecretResolution.Missing(
          unlock.message.ifBlank { "Vercel API unlock failed (${unlock.errorCode})." },
        )
      }
      ramVaultSecretCache = RamVaultSecretEntry(
        isVip = isVip,
        deviceId = deviceId,
        keyId = vipKeyForUnlock,
        vaultVersion = if (isVip) config.vipVaultVersion else config.freeVaultVersion,
        secret = unlock.secret,
        fetchedAtElapsedMs = SystemClock.elapsedRealtime(),
      )
      return RuntimeSecretResolution.Success(unlock.secret)
    }

    // Legacy / Fallback Path before Vercel URL is verified in Admin Panel
    if (!isVip) {
      if (
        ramEntry != null &&
        !ramEntry.isVip &&
        ramEntry.deviceId == deviceId &&
        (nowElapsed - ramEntry.fetchedAtElapsedMs) in 0L..RAM_SECRET_TTL_MS &&
        ramEntry.vaultVersion >= config.freeVaultVersion
      ) {
        return RuntimeSecretResolution.Success(ramEntry.secret)
      }

      return try {
        val slotSnap = db.collection(COL_RUNTIME_VAULT).document("free_slot").get(Source.SERVER).await()
        if (!slotSnap.exists()) {
          return RuntimeSecretResolution.Passwordless
        }
        val blob = slotSnap.getString("encryptedBlob").orEmpty()
        val slotVer = (slotSnap.getLong("vaultVersion") ?: 0L).coerceAtLeast(1L)
        val unsealed = RuntimeVault.unsealArchiveSecretFromServer(
          context = appContext,
          slotId = "free_slot",
          kind = "FREE",
          vaultVersion = slotVer,
          encryptedBlobB64 = blob,
        ) ?: return RuntimeSecretResolution.SecurityBlocked("Runtime vault verification failed.")

        ramVaultSecretCache = RamVaultSecretEntry(
          isVip = false,
          deviceId = deviceId,
          keyId = "",
          vaultVersion = slotVer,
          secret = unsealed,
          fetchedAtElapsedMs = SystemClock.elapsedRealtime(),
        )
        RuntimeSecretResolution.Success(unsealed)
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        RuntimeSecretResolution.Missing("Internet connection required to verify runtime credentials.")
      }
    }

    val localGrant = vaultStore.loadValidVipGrant(deviceId)
    val (cachedBlocked, _) = vaultStore.loadCachedBlockedStatus()
    if (
      localGrant != null &&
      !cachedBlocked &&
      ramEntry != null &&
      ramEntry.isVip &&
      ramEntry.deviceId == deviceId &&
      ramEntry.keyId == localGrant.keyId &&
      (nowElapsed - ramEntry.fetchedAtElapsedMs) in 0L..RAM_SECRET_TTL_MS &&
      ramEntry.vaultVersion >= config.vipVaultVersion &&
      computeRemainingSeconds(localGrant) > 0L
    ) {
      return RuntimeSecretResolution.Success(ramEntry.secret)
    }

    val verifyResult = verifyVipAccessOnlineOnce(deviceId, deviceName, forceBlockedCheck = false)
    val verified = verifyResult.getOrElse {
      return RuntimeSecretResolution.Missing("Internet connection required to verify VIP license.")
    }
    if (!verified.vipActive || verified.isBlocked) {
      invalidateRamVaultSecretCache()
      vaultStore.clearVipGrant()
      return RuntimeSecretResolution.SecurityBlocked(
        if (verified.isBlocked) "This device is blocked by Admin." else "VIP session expired or disabled by Admin.",
      )
    }

    val vipSlotToken = verified.vipSlotToken
    if (!HEX64_REGEX.matches(vipSlotToken)) {
      return RuntimeSecretResolution.Missing(
        "VIP runtime password is not configured yet. Ask Admin to save vault passwords in Admin Panel → Security.",
      )
    }

    return try {
      val slotSnap = db.collection(COL_RUNTIME_VAULT).document(vipSlotToken).get(Source.SERVER).await()
      if (!slotSnap.exists()) {
        return RuntimeSecretResolution.Missing(
          "VIP runtime vault slot unavailable. Ask Admin to re-save vault passwords.",
        )
      }
      val blob = slotSnap.getString("encryptedBlob").orEmpty()
      val slotVer = (slotSnap.getLong("vaultVersion") ?: 0L).coerceAtLeast(1L)
      val unsealed = RuntimeVault.unsealArchiveSecretFromServer(
        context = appContext,
        slotId = vipSlotToken,
        kind = "VIP",
        vaultVersion = slotVer,
        encryptedBlobB64 = blob,
      ) ?: return RuntimeSecretResolution.SecurityBlocked("VIP vault verification failed.")

      ramVaultSecretCache = RamVaultSecretEntry(
        isVip = true,
        deviceId = deviceId,
        keyId = verified.activeKey,
        vaultVersion = slotVer,
        secret = unsealed,
        fetchedAtElapsedMs = SystemClock.elapsedRealtime(),
      )
      RuntimeSecretResolution.Success(unsealed)
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      RuntimeSecretResolution.Missing("Internet connection required to verify VIP runtime credentials.")
    }
  }

  private fun generateRandomVipKey(rawPrefix: String = "ARIYAN"): String {
    val cleanPrefix = rawPrefix.trim()
      .uppercase()
      .filter { it in 'A'..'Z' || it in '0'..'9' }
      .take(12)
      .ifBlank { "ARIYAN" }
    val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    fun seg(n: Int) = buildString(n) {
      repeat(n) { append(alphabet[abs(random.nextInt()) % alphabet.length]) }
    }
    return "$cleanPrefix-${seg(4)}-${seg(4)}"
  }

  companion object {
    const val ADMIN_EMAIL = "mdrajababof23456@gmail.com"
    const val MAX_ADMIN_LOGIN_ATTEMPTS = 5
    val KEY_REGEX = Regex("^[a-zA-Z0-9_\\-]{4,64}$")
    val HEX64_REGEX = Regex("^[a-f0-9]{64}$")

    private const val COL_VIP_KEYS = "v5_vip_keys"
    private const val COL_BLOCKED_DEVICES = "v5_blocked_devices"
    private const val COL_TAMPER_ALERTS = "v5_tamper_alerts"
    private const val COL_APP_CONFIG = "v5_app_config"
    private const val COL_APP_POSTS = "v5_app_posts"
    private const val COL_APP_USERS = "v5_app_users"
    private const val COL_ADMINS = "v5_admins"
    private const val COL_ADMIN_LOCKOUTS = "v5_admin_lockouts"
    private const val COL_ADMIN_VAULT = "v5_admin_vault"
    private const val COL_ADMIN_AUTH_BOXES = "v5_admin_auth_boxes"
    private const val COL_ADMIN_SESSIONS = "v5_admin_sessions"
    private const val COL_ADMIN_OPS = "v5_admin_ops"
    private const val COL_ADMIN_SPACES = "v5_admin_spaces"
    private const val COL_RUNTIME_VAULT = "v5_runtime_vault"
    private const val COL_VERCEL_VAULT = "v5_vercel_vault"

    private const val PREFS_NAME = "admin_session_prefs_v5"
    private const val KEY_SESSION_ID = "session_id"
    private const val KEY_LIST_TOKEN = "list_token"
    private const val KEY_ADMIN_EMAIL = "admin_email"
    private const val KEY_PASS_VERSION = "password_version"
    private const val KEY_LOCKOUT_ATTEMPTS = "admin_lockout_attempts"
    private const val KEY_LOCKOUT_BLOCKED = "admin_lockout_blocked"
    private const val KEY_LOCKOUT_REASON = "admin_lockout_reason"

    private val bgTamperScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @SuppressLint("HardwareIds")
    fun computePersistentDeviceShieldId(context: Context): String {
      val existing = cachedDeviceShieldId
      if (existing.isNotEmpty()) return existing
      val appCtx = context.applicationContext
      val androidId = try {
        Settings.Secure.getString(appCtx.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
      } catch (_: Exception) {
        ""
      }
      val widevineHex = resolveWidevineDeviceUniqueHex()
      val raw = listOf(
        widevineHex,
        androidId,
        appCtx.packageName,
        Build.BOARD.orEmpty(),
        Build.BRAND.orEmpty(),
        Build.DEVICE.orEmpty(),
        Build.HARDWARE.orEmpty(),
        Build.MANUFACTURER.orEmpty(),
        Build.MODEL.orEmpty(),
        "A9X_V5_DEVICE",
      ).joinToString("|")
      val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
      val computed = digest.joinToString("") { "%02x".format(it) }
      cachedDeviceShieldId = computed
      return computed
    }

    private fun resolveWidevineDeviceUniqueHex(): String {
      var drm: MediaDrm? = null
      return try {
        val widevineUuid = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)
        drm = MediaDrm(widevineUuid)
        val idBytes = drm.getPropertyByteArray(MediaDrm.PROPERTY_DEVICE_UNIQUE_ID)
        if (idBytes.isNotEmpty()) {
          idBytes.joinToString("") { "%02x".format(it) }
        } else {
          ""
        }
      } catch (_: Throwable) {
        ""
      } finally {
        try {
          if (drm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
              drm.close()
            } else {
              @Suppress("DEPRECATION")
              drm.release()
            }
          }
        } catch (_: Throwable) {
        }
      }
    }

    fun reportTamperBanAsync(context: Context, reason: String) {
      val appCtx = context.applicationContext
      bgTamperScope.launch {
        val deviceId = computePersistentDeviceShieldId(appCtx)
        val deviceName = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim().ifBlank { "Android" }
        var handledByRepo = false
        try {
          val repo = VipAndPresenceRepository(appCtx)
          repo.reportTamperBan(deviceId, repo.computeReadableDeviceName(), reason)
          handledByRepo = true
        } catch (_: Throwable) {
        }
        if (!handledByRepo) {
          try {
            val vaultStore = LocalVipVaultStore(appCtx)
            val cfg = vaultStore.loadCachedGlobalConfig()
            val (armedUrl, armedPins) = vaultStore.loadArmedVercelEndpoint()
            val vUrl = cfg.vercelApiUrl.ifBlank { armedUrl }
            val vPins = cfg.vercelCertPins.ifBlank { armedPins }
            if (vUrl.isNotBlank() && vPins.isNotBlank()) {
              val dbId = runCatching { appCtx.getString(R.string.firestore_database_id) }.getOrDefault("(default)")
              val projId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
              val builtin = RuntimeVault.resolveBuiltinGatewaySecrets(appCtx, projId, dbId, ADMIN_EMAIL)
              val hmac = cfg.vercelHmacKey.ifBlank { builtin?.hmacSecret.orEmpty() }
              val reqPass = cfg.vercelRequestPass.ifBlank { builtin?.requestPass.orEmpty() }
              if (hmac.isNotBlank() && reqPass.isNotBlank()) {
                VercelApiClient.reportCrackAttempt(
                  rawUrl = vUrl,
                  certPinsCsv = vPins,
                  hmacSecret = hmac,
                  requestPass = reqPass,
                  deviceId = deviceId,
                  deviceName = deviceName,
                  reason = reason,
                  apkCertSha256 = IntegrityGuard.getSigningCertSha256(appCtx),
                  appVersion = BuildConfig.VERSION_NAME,
                )
              }
            }
          } catch (_: Throwable) {
          }
        }
      }
    }

    private data class RamVaultSecretEntry(
      val isVip: Boolean,
      val deviceId: String,
      val keyId: String,
      val vaultVersion: Long,
      val secret: String,
      val fetchedAtElapsedMs: Long,
    )

    private const val RAM_SECRET_TTL_MS = 900_000L

    @Volatile
    private var cachedDeviceShieldId: String = ""

    @Volatile
    private var ramVaultSecretCache: RamVaultSecretEntry? = null

    fun invalidateRamVaultSecretCache() {
      ramVaultSecretCache = null
    }

    fun sanitizeHttpUrl(raw: String): String {
      val trimmed = raw.trim().take(500)
      if (trimmed.isEmpty()) return ""
      val lower = trimmed.lowercase()
      return if (lower.startsWith("https://") || lower.startsWith("http://")) trimmed else ""
    }

    fun normalizePinnedCertHashesCsv(raw: String): String {
      return raw.split(',', ';', ' ', '\n')
        .map { it.trim().lowercase() }
        .filter { HEX64_REGEX.matches(it) }
        .distinct()
        .take(4)
        .joinToString(",")
    }
  }
}
