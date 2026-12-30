package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.model.AuthAccountState
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Tailored recursive Context unwrap for Compose + AndroidX Credential Manager.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}

/**
 * Google Sign-In via Jetpack Credential Manager exclusively (no anonymous or email/password auth).
 */
object GoogleAuthHelper {

    fun currentAccountState(): AuthAccountState {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return AuthAccountState()
        return AuthAccountState(
            isSignedIn = true,
            uid = user.uid,
            displayName = user.displayName.orEmpty().ifBlank { user.email?.substringBefore("@").orEmpty() },
            email = user.email.orEmpty(),
            photoUrl = user.photoUrl?.toString().orEmpty(),
        )
    }

    private fun resolveWebClientId(context: Context): String {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (resId == 0) return ""
        return runCatching { context.getString(resId) }.getOrDefault("")
    }

    suspend fun attemptAutoSignIn(context: Context): AuthAccountState {
        val existing = runCatching { Firebase.auth.currentUser }.getOrNull()
        if (existing != null) return currentAccountState()

        val webClientId = resolveWebClientId(context)
        if (webClientId.isBlank()) return AuthAccountState()

        val activity = context.findActivity() ?: return AuthAccountState()
        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = CredentialManager.create(context).getCredential(activity, request)
            handleCredentialResult(result)
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            AuthAccountState()
        } catch (_: GetCredentialCancellationException) {
            AuthAccountState()
        } catch (_: GetCredentialException) {
            AuthAccountState()
        } catch (_: Exception) {
            AuthAccountState()
        }
    }

    suspend fun signInInteractive(context: Context): Result<AuthAccountState> {
        val webClientId = resolveWebClientId(context)
        if (webClientId.isBlank()) {
            return Result.failure(
                IllegalStateException("Google Sign-In client ID missing. Ensure OAuth web client is configured in Firebase."),
            )
        }
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to locate active window for Google Sign-In."))

        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = CredentialManager.create(context).getCredential(activity, request)
            Result.success(handleCredentialResult(result))
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Google Sign-In was cancelled."))
        } catch (e: NoCredentialException) {
            Result.failure(IllegalStateException("No Google account available on this device. Add one in Android Settings."))
        } catch (e: GetCredentialException) {
            Result.failure(IllegalStateException(e.errorMessage?.toString() ?: "Google Sign-In failed (${e.type})."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun handleCredentialResult(result: GetCredentialResponse): AuthAccountState {
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            Firebase.auth.signInWithCredential(firebaseCred).await()
            return currentAccountState()
        }
        throw IllegalStateException("Unexpected credential type returned by Google Sign-In.")
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            runCatching { Firebase.auth.signOut() }
            runCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
        }
    }
}
