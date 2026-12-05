package com.example.firebase

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.AuthStateListener { auth ->
    trySend(auth.currentUser)
  }
  addAuthStateListener(listener)
  awaitClose { removeAuthStateListener(listener) }
}

private suspend fun finalizeSignedInUser(
  credentialManager: CredentialManager?,
  repo: VipAndPresenceRepository,
  onAdminAuthSuccess: (email: String) -> Unit,
  onNotAdmin: (attemptedEmail: String) -> Unit,
) {
  val current = Firebase.auth.currentUser
  val email = current?.email?.takeIf { it.isNotBlank() }
    ?: current?.providerData?.firstOrNull { !it.email.isNullOrBlank() }?.email.orEmpty()
  val isAdmin = repo.checkIsAdmin()
  if (isAdmin) {
    onAdminAuthSuccess(email)
  } else {
    withContext(NonCancellable) {
      try {
        credentialManager?.clearCredentialState(ClearCredentialStateRequest())
      } catch (_: Exception) {
      }
      Firebase.auth.signOut()
    }
    onNotAdmin(email)
  }
}

/**
 * Opens Google account picker listing all Gmail accounts on the device via Credential Manager.
 * If the signed-in account is NOT an admin in Firebase, it signs out cleanly and invokes [onNotAdmin].
 */
fun onGoogleAdminLoginClicked(
  context: Context,
  credentialManager: CredentialManager,
  repo: VipAndPresenceRepository,
  scope: CoroutineScope,
  onAdminAuthSuccess: (email: String) -> Unit,
  onNotAdmin: (attemptedEmail: String) -> Unit,
  onAuthError: (String) -> Unit,
  onAuthCancelled: (diagnostic: String) -> Unit = {},
) {
  val clientId = try {
    context.getString(R.string.default_web_client_id)
  } catch (_: Exception) {
    onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
    return
  }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder()
    .addCredentialOption(signInOption)
    .build()
  scope.launch {
    try {
      val activityContext = (context as? Activity) ?: context
      val cred = credentialManager.getCredential(activityContext, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        finalizeSignedInUser(
          credentialManager = credentialManager,
          repo = repo,
          onAdminAuthSuccess = onAdminAuthSuccess,
          onNotAdmin = onNotAdmin,
        )
      } else {
        onAuthError("Unexpected credential type returned by Google Sign-In.")
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      val shaPrefix = readApkSigningSha1(context)
      val diag = buildString {
        append(e.message?.takeIf { it.isNotBlank() } ?: "Cancelled")
        if (shaPrefix.isNotBlank()) {
          append(" · SHA1:")
          append(shaPrefix)
        }
      }
      Log.w(AUTH_TAG, "Google Sign-In cancelled or dismissed: $diag", e)
      onAuthCancelled(diag)
    } catch (e: NoCredentialException) {
      Log.w(AUTH_TAG, "No Google account available for sign-in: ${e.message}", e)
      onAuthError("No Google (Gmail) account found on this device. Please use 'Login with Browser' below.")
    } catch (e: GetCredentialProviderConfigurationException) {
      Log.e(AUTH_TAG, "Credential provider configuration error: ${e.message}", e)
      onAuthError("Play Services sign-in prompt unavailable—please tap 'Login with Browser' below.")
    } catch (e: Exception) {
      Log.e(AUTH_TAG, "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Google Sign-In failed. Please try again.")
    }
  }
}

/**
 * Fallback Google OAuth flow via Firebase Auth Custom Tab / Browser (`GenericIdpActivity`),
 * which works reliably across OEM ROMs and regardless of Play Services Credential Manager quirks.
 */
fun onGoogleAdminBrowserLoginClicked(
  activity: Activity,
  repo: VipAndPresenceRepository,
  scope: CoroutineScope,
  onAdminAuthSuccess: (email: String) -> Unit,
  onNotAdmin: (attemptedEmail: String) -> Unit,
  onAuthError: (String) -> Unit,
) {
  scope.launch {
    try {
      val pendingTask = Firebase.auth.pendingAuthResult
      val result: AuthResult = if (pendingTask != null) {
        pendingTask.await()
      } else {
        val provider = OAuthProvider.newBuilder("google.com")
          .addCustomParameter("prompt", "select_account")
          .build()
        Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
      }
      if (result.user != null || Firebase.auth.currentUser != null) {
        finalizeSignedInUser(
          credentialManager = null,
          repo = repo,
          onAdminAuthSuccess = onAdminAuthSuccess,
          onNotAdmin = onNotAdmin,
        )
      } else {
        onAuthError("Google sign-in did not return a user.")
      }
    } catch (e: CancellationException) {
      if (!currentCoroutineContext().isActive) throw e
      Log.w(AUTH_TAG, "Browser Google Sign-In cancelled by user", e)
      onAuthError("Browser sign-in was cancelled. Tap the button again to retry.")
    } catch (e: Exception) {
      Log.e(AUTH_TAG, "Browser Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Browser Google Sign-In failed. Please try again.")
    }
  }
}

suspend fun consumePendingGoogleAuthIfAny(
  repo: VipAndPresenceRepository,
  onAdminAuthSuccess: (email: String) -> Unit,
  onNotAdmin: (attemptedEmail: String) -> Unit,
) {
  val pending = Firebase.auth.pendingAuthResult ?: return
  try {
    val result = pending.await()
    if (result.user != null || Firebase.auth.currentUser != null) {
      finalizeSignedInUser(
        credentialManager = null,
        repo = repo,
        onAdminAuthSuccess = onAdminAuthSuccess,
        onNotAdmin = onNotAdmin,
      )
    }
  } catch (e: CancellationException) {
    if (!currentCoroutineContext().isActive) throw e
  } catch (e: Exception) {
    Log.w(AUTH_TAG, "Pending auth result ignored: ${e.message}")
  }
}

@Suppress("DEPRECATION")
fun readApkSigningSha1(context: Context): String {
  return try {
    val pm = context.packageManager
    val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
      val signingInfo = info.signingInfo ?: return ""
      if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
    } else {
      pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
    }
    val certBytes = certs?.firstOrNull()?.toByteArray() ?: return ""
    val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
    digest.joinToString(":") { "%02X".format(it) }.take(17)
  } catch (_: Exception) {
    ""
  }
}

fun signOutFromFirebase(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
      } finally {
        Firebase.auth.signOut()
        onSignOutComplete()
      }
    }
  }
}
