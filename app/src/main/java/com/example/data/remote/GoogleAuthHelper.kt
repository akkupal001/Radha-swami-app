package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object GoogleAuthHelper {
    private const val TAG = "GoogleAuthHelper"

    private fun webClientId(context: Context): String =
        context.getString(R.string.default_web_client_id)

    /**
     * Silent startup auto sign-in using GetGoogleIdOption with filterByAuthorizedAccounts = true.
     * Never shows an unexpected popup if no authorized account exists on the device.
     */
    suspend fun attemptAutoSignIn(context: Context): FirebaseUser? {
        Firebase.auth.currentUser?.let { return it }
        val activity = context.findActivity() ?: return null
        val clientId = runCatching { webClientId(context) }.getOrNull().orEmpty()
        if (clientId.isBlank()) return null

        return try {
            val credentialManager = CredentialManager.create(activity)
            val option = GetGoogleIdOption.Builder()
                .setServerClientId(clientId)
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val response = credentialManager.getCredential(activity, request)
            signInWithGoogleCredential(response.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.d(TAG, "No authorized Google account for silent sign-in")
            null
        } catch (e: GetCredentialCancellationException) {
            Log.d(TAG, "Auto sign-in cancelled")
            null
        } catch (e: Exception) {
            Log.d(TAG, "Auto sign-in skipped: ${e.message}")
            null
        }
    }

    /**
     * Interactive Google Sign-In triggered by an explicit user tap.
     * Uses GetSignInWithGoogleOption exclusively (one credential option per request).
     */
    suspend fun signInInteractive(context: Context): Result<FirebaseUser> {
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to open Google Sign-In screen."))
        val clientId = runCatching { webClientId(context) }.getOrNull().orEmpty()
        if (clientId.isBlank()) {
            return Result.failure(IllegalStateException("Google Sign-In configuration missing."))
        }

        return try {
            val credentialManager = CredentialManager.create(activity)
            val option = GetSignInWithGoogleOption.Builder(clientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val response = credentialManager.getCredential(activity, request)
            val user = signInWithGoogleCredential(response.credential)
                ?: return Result.failure(IllegalStateException("Google Sign-In did not return a user account."))
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Google Sign-In cancelled."))
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Credential Manager error: ${e.message}", e)
            Result.failure(IllegalStateException("Google Sign-In failed: ${e.localizedMessage ?: "Try again"}"))
        } catch (e: Exception) {
            Log.w(TAG, "Sign-in error: ${e.message}", e)
            Result.failure(e)
        }
    }

    private suspend fun signInWithGoogleCredential(
        credential: androidx.credentials.Credential
    ): FirebaseUser? {
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return null
        }
        val tokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCred = GoogleAuthProvider.getCredential(tokenCredential.idToken, null)
        return Firebase.auth.signInWithCredential(firebaseCred).await().user
    }

    suspend fun signOut(context: Context, onBeforeSignOut: suspend () -> Unit = {}) {
        withContext(NonCancellable) {
            runCatching { onBeforeSignOut() }
            runCatching {
                val cm = CredentialManager.create(context)
                cm.clearCredentialState(ClearCredentialStateRequest())
            }
            runCatching { Firebase.auth.signOut() }
        }
    }
}
