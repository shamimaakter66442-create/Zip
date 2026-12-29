package com.example.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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

tailrec fun Context?.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

object GoogleAuthHelper {
  private const val TAG = "Auth"

  private fun getWebClientId(context: Context): String {
    val resId =
      context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    return if (resId != 0) runCatching { context.getString(resId) }.getOrNull().orEmpty() else ""
  }

  /**
   * Attempts silent startup sign-in using GetGoogleIdOption with authorized accounts only.
   * Uses a single credential option per GetCredentialRequest as required by Credential Manager.
   */
  suspend fun attemptAutoSignIn(context: Context): FirebaseUser? {
    val activity = context.findActivity() ?: return null
    val auth = runCatching { Firebase.auth }.getOrNull() ?: return null
    if (auth.currentUser != null) return auth.currentUser
    val clientId = getWebClientId(context)
    if (clientId.isBlank()) {
      Log.w(TAG, "default_web_client_id missing; skipping auto sign-in.")
      return null
    }
    return try {
      val cm = CredentialManager.create(activity)
      val googleIdOption =
        GetGoogleIdOption.Builder()
          .setFilterByAuthorizedAccounts(true)
          .setServerClientId(clientId)
          .setAutoSelectEnabled(true)
          .build()
      val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
      val response = cm.getCredential(request = request, context = activity)
      val credential = response.credential
      if (
        credential is CustomCredential &&
          credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val tokenCred = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCred = GoogleAuthProvider.getCredential(tokenCred.idToken, null)
        Firebase.auth.signInWithCredential(firebaseCred).await().user
      } else {
        null
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: NoCredentialException) {
      Log.d(TAG, "No authorized Google credential for silent sign-in.")
      null
    } catch (e: GetCredentialCancellationException) {
      Log.w(TAG, "Auto sign-in cancelled by user: ${e.message}")
      null
    } catch (e: Exception) {
      Log.w(TAG, "Auto sign-in unavailable: ${e.message}")
      null
    }
  }

  /**
   * Launches interactive Google Sign-In via Credential Manager (GetSignInWithGoogleOption).
   */
  suspend fun signInWithGoogle(context: Context): Result<FirebaseUser> {
    val activity =
      context.findActivity()
        ?: return Result.failure(IllegalStateException("Activity context unavailable."))
    val clientId = getWebClientId(context)
    if (clientId.isBlank()) {
      return Result.failure(
        IllegalStateException("Google OAuth client ID is not configured in google-services.json.")
      )
    }
    return try {
      val cm = CredentialManager.create(activity)
      val option = GetSignInWithGoogleOption.Builder(clientId).build()
      val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
      val response = cm.getCredential(request = request, context = activity)
      val credential = response.credential
      if (
        credential is CustomCredential &&
          credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val tokenCred = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCred = GoogleAuthProvider.getCredential(tokenCred.idToken, null)
        val user =
          Firebase.auth.signInWithCredential(firebaseCred).await().user
            ?: return Result.failure(IllegalStateException("Firebase sign-in returned no user."))
        Result.success(user)
      } else {
        Result.failure(IllegalStateException("Unsupported credential type returned by device."))
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (e: GetCredentialCancellationException) {
      Log.w(TAG, "Google sign-in cancelled: ${e.message}")
      Result.failure(SignInCancelledException())
    } catch (e: GetCredentialException) {
      Log.e(TAG, "Credential Manager error: ${e.type} - ${e.message}", e)
      Result.failure(
        IllegalStateException(
          "Google Sign-In failed (${e.message ?: e.type}). Check Google account & Play Services."
        )
      )
    } catch (e: Exception) {
      Log.e(TAG, "Google Sign-In error", e)
      Result.failure(e)
    }
  }

  /**
   * Signs out of Firebase Auth and clears Credential Manager state under NonCancellable.
   */
  suspend fun signOut(context: Context) {
    withContext(NonCancellable) {
      runCatching { Firebase.auth.signOut() }
      runCatching {
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
      }
    }
  }
}

class SignInCancelledException : Exception("Sign-in cancelled.")

@Composable
fun GoogleSignInButton(
  isLoading: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  label: String = "Continue with Google",
) {
  OutlinedButton(
    onClick = onClick,
    enabled = !isLoading,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
    modifier = modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("google_sign_in_button"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (isLoading) {
        CircularProgressIndicator(
          modifier = Modifier.size(20.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.primary,
        )
      } else {
        Icon(
          imageVector = Icons.Rounded.AccountCircle,
          contentDescription = "Google account",
          modifier = Modifier.size(22.dp),
          tint = MaterialTheme.colorScheme.primary,
        )
      }
      Text(
        text = if (isLoading) "Connecting Google Account…" else label,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}
