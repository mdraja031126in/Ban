package com.example.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.diagnostics.DiagnosticLogger
import com.example.diagnostics.LogCategory
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class AuthUserState(
  val isAuthenticated: Boolean = false,
  val uid: String? = null,
  val email: String? = null,
  val displayName: String? = null,
  val isEmailVerified: Boolean = false
)

object AuthManager {
  private const val TAG = "AuthManager"
  private val authScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.IO) }

  private val _userState = MutableStateFlow(AuthUserState())
  val userState: StateFlow<AuthUserState> = _userState.asStateFlow()

  private var authListenerRegistered = false

  init {
    attachAuthStateListener()
  }

  private fun ensureFirebaseInitialized(context: Context? = null): Boolean {
    return try {
      val appContext = context?.applicationContext ?: FirebaseApp.getInstance().applicationContext
      val apps = FirebaseApp.getApps(appContext)
      if (apps.isEmpty() && context != null) {
        FirebaseApp.initializeApp(appContext)
      }
      FirebaseApp.getApps(appContext).isNotEmpty()
    } catch (_: Throwable) {
      false
    }
  }

  private fun resolveWebClientId(context: Context): String? {
    // 1. Generated R.string.default_web_client_id from google-services plugin
    runCatching {
      val str = context.getString(R.string.default_web_client_id).trim()
      if (str.isNotEmpty()) return str
    }
    // 2. Dynamic resource identifier lookup fallback
    return runCatching {
      val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
      if (resId != 0) context.getString(resId).trim().takeIf { it.isNotEmpty() } else null
    }.getOrNull()
  }

  fun attachAuthStateListener() {
    if (authListenerRegistered) return
    try {
      if (FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty()) {
        val auth = FirebaseAuth.getInstance()
        auth.addAuthStateListener { firebaseAuth ->
          val u = firebaseAuth.currentUser
          if (u != null) {
            _userState.value = AuthUserState(
              isAuthenticated = true,
              uid = u.uid,
              email = u.email,
              displayName = u.displayName ?: u.email?.substringBefore('@') ?: "Creator",
              isEmailVerified = u.isEmailVerified
            )
            DiagnosticLogger.info(LogCategory.AUTH, TAG, "Auth state updated: Logged in as ${u.email}")
          } else {
            _userState.value = AuthUserState(isAuthenticated = false)
            DiagnosticLogger.info(LogCategory.AUTH, TAG, "Auth state updated: Signed out.")
          }
        }
        authListenerRegistered = true
      }
    } catch (_: Throwable) {
      DiagnosticLogger.warn(LogCategory.AUTH, TAG, "Auth state listener skipped (offline/uninitialized)", "AUTH_INIT_SKIP")
    }
  }

  val currentUser: FirebaseUser?
    get() = try {
      if (ensureFirebaseInitialized()) {
        FirebaseAuth.getInstance().currentUser
      } else null
    } catch (_: Throwable) {
      null
    }

  suspend fun attemptAutoSignIn(context: Context): Result<String?> {
    if (!ensureFirebaseInitialized(context)) return Result.success(null)
    val existing = currentUser
    if (existing != null) {
      attachAuthStateListener()
      return Result.success(existing.displayName ?: existing.email)
    }
    val webClientId = resolveWebClientId(context) ?: return Result.success(null)
    return try {
      val credentialManager = CredentialManager.create(context)
      val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setAutoSelectEnabled(true)
        .setServerClientId(webClientId)
        .build()
      val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
      val result = credentialManager.getCredential(context, request)
      val credential = result.credential
      if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val tokenCred = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCred = GoogleAuthProvider.getCredential(tokenCred.idToken, null)
        val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
        attachAuthStateListener()
        val u = authResult.user
        Result.success(u?.displayName ?: u?.email)
      } else {
        Result.success(null)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: NoCredentialException) {
      Result.success(null)
    } catch (_: GetCredentialException) {
      Result.success(null)
    } catch (t: Throwable) {
      DiagnosticLogger.warn(LogCategory.AUTH, TAG, "Auto sign-in skipped: ${t.message}", "G_AUTOSIGNIN_SKIP")
      Result.success(null)
    }
  }

  suspend fun signInWithGoogle(context: Context): Result<String> {
    if (!ensureFirebaseInitialized(context)) {
      return Result.failure(Exception("Firebase is not configured for this build."))
    }

    val webClientId = resolveWebClientId(context)
      ?: return Result.failure(Exception("Google Sign-In is unavailable: missing default_web_client_id in google-services.json."))

    return try {
      val credentialManager = CredentialManager.create(context)
      val googleIdOption = GetSignInWithGoogleOption.Builder(webClientId).build()
      val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()

      val result = credentialManager.getCredential(context, request)
      val credential = result.credential

      if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCred = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
        val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
        val user = authResult.user
        attachAuthStateListener()
        val displayName = user?.displayName ?: user?.email ?: "Google User"
        DiagnosticLogger.info(LogCategory.AUTH, TAG, "Google Sign-In successful for $displayName")
        Result.success(displayName)
      } else {
        Result.failure(Exception("Invalid credential type received from Google."))
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: GetCredentialCancellationException) {
      DiagnosticLogger.info(LogCategory.AUTH, TAG, "Google Sign-In cancelled by user.")
      Result.failure(Exception("Google Sign-In was cancelled."))
    } catch (e: GetCredentialException) {
      DiagnosticLogger.warn(LogCategory.AUTH, TAG, "Google Sign-In unavailable or dismissed: ${e.message}", "G_SIGNIN_CANCEL")
      Result.failure(Exception(e.message ?: "Google Sign-In unavailable on this device."))
    } catch (t: Throwable) {
      val friendlyMsg = translateAuthError(t)
      DiagnosticLogger.error(LogCategory.AUTH, TAG, "Google Sign-In error: $friendlyMsg", "G_SIGNIN_ERR", t)
      Result.failure(Exception(friendlyMsg))
    }
  }

  suspend fun signOutSuspend(
    context: Context? = null,
    beforeFirebaseSignOut: suspend () -> Unit = {}
  ) {
    withContext(NonCancellable) {
      try {
        beforeFirebaseSignOut()
      } catch (t: Throwable) {
        DiagnosticLogger.warn(LogCategory.AUTH, TAG, "Pre-signout cleanup warning: ${t.message}", "SIGNOUT_CLEANUP")
      }
      if (context != null) {
        runCatching {
          CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
      }
      try {
        if (ensureFirebaseInitialized(context)) {
          FirebaseAuth.getInstance().signOut()
        }
        _userState.value = AuthUserState(isAuthenticated = false)
        DiagnosticLogger.info(LogCategory.AUTH, TAG, "User signed out successfully.")
      } catch (t: Throwable) {
        DiagnosticLogger.warn(LogCategory.AUTH, TAG, "Sign out encountered exception: ${t.message}", "SIGNOUT_WARN")
      }
    }
  }

  fun signOut(
    context: Context? = null,
    beforeFirebaseSignOut: suspend () -> Unit = {}
  ) {
    authScope.launch {
      signOutSuspend(context, beforeFirebaseSignOut)
    }
  }

  private fun translateAuthError(t: Throwable): String {
    return when (t) {
      is FirebaseNetworkException -> "Network error. Please check your internet connection and retry."
      is FirebaseAuthException -> t.localizedMessage ?: "Authentication service error. Please try again later."
      else -> t.localizedMessage ?: "An unexpected authentication error occurred."
    }
  }
}
