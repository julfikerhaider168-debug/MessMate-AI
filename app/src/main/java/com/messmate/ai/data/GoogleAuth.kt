package com.messmate.ai.data

import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.CustomCredential
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await

class GoogleAuth(private val appContext: Context, private val repository: FirebaseRepository) {
    suspend fun signIn(activityContext: Context) = authenticate(activityContext, linkCurrentAccount = false)

    suspend fun linkToCurrentAccount(activityContext: Context) = authenticate(activityContext, linkCurrentAccount = true)

    private suspend fun authenticate(activityContext: Context, linkCurrentAccount: Boolean) {
        val clientId = appContext.getString(com.messmate.ai.R.string.default_web_client_id)
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(clientId)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val activity = activityContext.findActivity()
            ?: error("Google sign-in needs an Activity context. Reopen the sign-in screen and try again.")
        val credential = CredentialManager.create(activity.applicationContext).getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val google = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(google.idToken, null)
            val current = repository.auth.currentUser
            if (linkCurrentAccount) {
                requireNotNull(current) { "Sign in before linking Google." }
                current.linkWithCredential(firebaseCredential).await()
            } else {
                repository.auth.signInWithCredential(firebaseCredential).await()
            }
        } else error("Google account credential was not returned")
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
