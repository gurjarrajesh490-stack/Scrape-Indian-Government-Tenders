package com.example.data.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

/** Recursively unwraps ContextWrapper (e.g., dialogs, bottom sheets) to find host Activity. */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/** Silent startup check using GetGoogleIdOption with a single option per request. */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit = {},
    onUnauthenticated: () -> Unit = {}
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

/** Interactive Google Sign-In flow using GetSignInWithGoogleOption exclusively. */
fun launchGoogleSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val clientId = resolveWebClientId(context) ?: run {
        onAuthError("Google Sign-In configuration missing: add google-services.json (or GOOGLE_SERVICES_JSON secret in GitHub) and rebuild.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned.")
            }
        } catch (e: GetCredentialCancellationException) {
            val rawMsg = e.message.orEmpty()
            Log.w(AUTH_TAG, "Google Sign-In cancelled/rejected: $rawMsg", e)
            val looksLikeConfigError = rawMsg.contains("28444", ignoreCase = true) ||
                rawMsg.contains("developer console", ignoreCase = true) ||
                rawMsg.contains("reauth", ignoreCase = true) ||
                rawMsg.contains("16:", ignoreCase = true) ||
                rawMsg.contains("10:", ignoreCase = true) ||
                rawMsg.contains("not set up", ignoreCase = true) ||
                rawMsg.contains("error", ignoreCase = true) ||
                rawMsg.contains("failed", ignoreCase = true)
            if (looksLikeConfigError) {
                val sha1 = getAppSigningSha1(context) ?: "unavailable"
                onAuthError(
                    "Google Sign-In blocked by SHA-1 or Firebase config.\n" +
                        "Check: Firebase Console → Auth → Google = Enabled, and add this APK SHA-1:\n$sha1\n($rawMsg)"
                )
            } else if (rawMsg.isNotBlank() && !rawMsg.contains("by the user", ignoreCase = true)) {
                val sha1 = getAppSigningSha1(context) ?: "unavailable"
                onAuthError("Google Sign-In cancelled: $rawMsg\nAPK SHA-1: $sha1")
            } else {
                onAuthCancelled()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            val rawMsg = e.localizedMessage ?: e.message ?: "Sign in failed. Please try again."
            val sha1Hint = if (rawMsg.contains("28444", ignoreCase = true) ||
                rawMsg.contains("developer", ignoreCase = true) ||
                rawMsg.contains("reauth", ignoreCase = true) ||
                rawMsg.contains("10:", ignoreCase = true)
            ) {
                "\nAPK SHA-1: ${getAppSigningSha1(context) ?: "unavailable"}"
            } else {
                ""
            }
            onAuthError("$rawMsg$sha1Hint")
        }
    }
}

/** Safely clears Credential Manager state and signs out from Firebase Auth inside NonCancellable. */
fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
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

/** Signs in with Email & Password using Firebase Auth (requires Email/Password enabled in Firebase Console). */
fun signInWithEmailPassword(
    email: String,
    password: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    scope.launch {
        try {
            Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await()
            onSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Email sign-in failed", e)
            onError(mapEmailAuthError(e))
        }
    }
}

/** Creates an account with Email & Password and sends a Firebase verification email link. */
fun registerWithEmailVerification(
    email: String,
    password: String,
    scope: CoroutineScope,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit
) {
    scope.launch {
        try {
            val result = Firebase.auth.createUserWithEmailAndPassword(email.trim(), password).await()
            result.user?.sendEmailVerification()?.await()
            onSuccess("Verification link sent to ${email.trim()}. Check your inbox/spam folder.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Account creation failed", e)
            onError(mapEmailAuthError(e))
        }
    }
}

/** Sends a Firebase password reset / setup email link (real backend email via Firebase Auth). */
fun sendPasswordResetEmailLink(
    email: String,
    scope: CoroutineScope,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit
) {
    scope.launch {
        try {
            Firebase.auth.sendPasswordResetEmail(email.trim()).await()
            onSuccess("Reset/set password link sent to ${email.trim()}. Check your inbox/spam folder.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Password reset email failed", e)
            onError(mapEmailAuthError(e))
        }
    }
}

private fun mapEmailAuthError(e: Exception): String {
    val msg = e.localizedMessage ?: e.message ?: "Authentication failed."
    return when {
        msg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
            msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
            msg.contains("disabled", ignoreCase = true) ->
            "Email/Password login is not enabled yet in Firebase Console. Enable it in Authentication → Sign-in method, or use Continue with Google."
        msg.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) ||
            msg.contains("wrong-password", ignoreCase = true) ->
            "Invalid Login ID or password. Use Generate / Forgot password to reset."
        msg.contains("already in use", ignoreCase = true) ->
            "This email is already registered. Use Forgot password or sign in directly."
        else -> msg
    }
}

/**
 * Looks up Google Services generated default_web_client_id without hardcoding it
 * or breaking compilation when google-services.json is absent on a CI runner.
 */
private fun resolveWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return try {
        context.getString(resId).takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}

/** Returns colon-separated uppercase SHA-1 of the currently installed APK signing certificate. */
@Suppress("DEPRECATION")
private fun getAppSigningSha1(context: Context): String? = try {
    val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES
        )
    } else {
        context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNATURES
        )
    }
    val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
    } else {
        pkgInfo.signatures?.firstOrNull()?.toByteArray()
    } ?: return null
    val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
    digest.joinToString(":") { "%02X".format(it) }
} catch (_: Exception) {
    null
}
