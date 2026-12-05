package com.example.security

import android.content.Context
import android.os.Build
import android.util.Base64
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.IntegrityTokenRequest
import java.security.MessageDigest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class PlayIntegrityAttestation(
  val token: String = "",
  val nonceHash: String = "",
  val status: String = "UNAVAILABLE",
)

object PlayIntegrityHelper {

  private fun isRobolectricHost(): Boolean {
    return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
  }

  fun buildAttestationNonce(
    deviceId: String,
    mode: String,
    timestampMs: Long,
    nonceHex: String,
  ): String {
    val digest = MessageDigest.getInstance("SHA-256")
      .digest("ARIYAN_V5_PI|$deviceId|$mode|$timestampMs|$nonceHex".toByteArray(Charsets.UTF_8))
    return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
  }

  suspend fun requestIntegrityAttestation(
    context: Context,
    deviceId: String,
    mode: String,
    timestampMs: Long,
    nonceHex: String,
    timeoutMs: Long = 4_500L,
  ): PlayIntegrityAttestation {
    val nonceB64 = buildAttestationNonce(deviceId, mode, timestampMs, nonceHex)
    if (isRobolectricHost()) {
      return PlayIntegrityAttestation(
        token = "",
        nonceHash = nonceB64,
        status = "ROBOLECTRIC_SKIP",
      )
    }

    val token = withTimeoutOrNull(timeoutMs) {
      suspendCancellableCoroutine<String> { cont ->
        try {
          val manager = IntegrityManagerFactory.create(context.applicationContext)
          val req = IntegrityTokenRequest.builder()
            .setNonce(nonceB64)
            .build()
          manager.requestIntegrityToken(req)
            .addOnSuccessListener { response ->
              if (cont.isActive) {
                cont.resume(response?.token()?.trim().orEmpty())
              }
            }
            .addOnFailureListener {
              if (cont.isActive) {
                cont.resume("")
              }
            }
        } catch (_: Throwable) {
          if (cont.isActive) {
            cont.resume("")
          }
        }
      }
    }.orEmpty()

    return PlayIntegrityAttestation(
      token = token,
      nonceHash = nonceB64,
      status = if (token.isNotBlank()) "PLAY_INTEGRITY_OK" else "PLAY_INTEGRITY_UNAVAILABLE",
    )
  }
}
