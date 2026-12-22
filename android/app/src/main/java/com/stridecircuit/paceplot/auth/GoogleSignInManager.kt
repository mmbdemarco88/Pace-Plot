package com.stridecircuit.paceplot.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.stridecircuit.paceplot.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.time.Instant

data class AuthUser(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String? = null
)

sealed class SignInResult {
    data class Success(val user: AuthUser) : SignInResult()
    data object Cancelled : SignInResult()
    data class Failure(val message: String) : SignInResult()
}

/**
 * Native Android Google Sign-In powered by Jetpack Credential Manager + Firebase Auth.
 * Syncs the runner profile to Firestore `users/{uid}` following `firestore.rules`.
 */
class GoogleSignInManager {

    private val _currentUser = MutableStateFlow<AuthUser?>(readCurrentFirebaseUser())
    val currentUser: StateFlow<AuthUser?> = _currentUser.asStateFlow()

    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        _currentUser.value = auth.currentUser?.toAuthUser()
    }

    init {
        try {
            FirebaseAuth.getInstance().addAuthStateListener(authListener)
        } catch (_: Exception) {
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): SignInResult {
        val credentialManager = CredentialManager.create(activityContext)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(activityContext, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
                val fbUser = authResult.user
                    ?: return SignInResult.Failure("Firebase sign-in returned no user.")
                val authUser = fbUser.toAuthUser()
                _currentUser.value = authUser
                syncUserProfileToFirestore(authUser)
                SignInResult.Success(authUser)
            } else {
                SignInResult.Failure("Unsupported credential type returned.")
            }
        } catch (_: GetCredentialCancellationException) {
            SignInResult.Cancelled
        } catch (e: GetCredentialException) {
            SignInResult.Failure(e.errorMessage?.toString() ?: "Google Sign-In unavailable on this device.")
        } catch (e: Exception) {
            SignInResult.Failure(e.localizedMessage ?: "Sign-in failed.")
        }
    }

    suspend fun signOut(activityContext: Context) {
        try {
            FirebaseAuth.getInstance().signOut()
        } catch (_: Exception) {
        }
        try {
            CredentialManager.create(activityContext).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: Exception) {
        }
        _currentUser.value = null
    }

    private suspend fun syncUserProfileToFirestore(user: AuthUser) {
        try {
            val app = FirebaseApp.getInstance()
            val db = FirebaseFirestore.getInstance(app, BuildConfig.FIRESTORE_DATABASE_ID)
            val nowIso = Instant.now().toString()
            val payload = mapOf(
                "displayName" to user.displayName.take(100),
                "email" to user.email.take(150),
                "photoURL" to (user.photoUrl ?: "").take(500),
                "updatedAt" to nowIso
            )
            db.collection("users").document(user.uid).set(payload, SetOptions.merge()).await()
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        try {
            FirebaseAuth.getInstance().removeAuthStateListener(authListener)
        } catch (_: Exception) {
        }
    }

    private fun readCurrentFirebaseUser(): AuthUser? = try {
        FirebaseAuth.getInstance().currentUser?.toAuthUser()
    } catch (_: Exception) {
        null
    }

    private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
        uid = uid,
        displayName = displayName?.ifBlank { null } ?: "Pace Plot Runner",
        email = email.orEmpty(),
        photoUrl = photoUrl?.toString()
    )
}
