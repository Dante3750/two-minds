package io.github.dante3750.twominds.data

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import io.github.dante3750.twominds.BuildConfig
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * "Continue with Google": shows the phone's own Google account picker and returns an ID token for Supabase.
 * Returns false if the person closed the picker. The nonce ties the token to this one sign-in.
 */
suspend fun googleSignIn(activity: Context, api: Api): Boolean {
    val raw = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    val hashed = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
    val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT_ID).setNonce(hashed).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    val result = try {
        CredentialManager.create(activity).getCredential(activity, request)
    } catch (e: GetCredentialCancellationException) {
        return false
    } catch (e: NoCredentialException) {
        throw ApiException("No Google account on this phone. Add one in Settings, or use email.")
    } catch (e: GetCredentialException) {
        throw ApiException("Google sign-in didn't work here. Use email instead.")
    }
    val c = result.credential
    if (c !is CustomCredential || c.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        throw ApiException("Google sign-in didn't work here. Use email instead.")
    api.signInWithGoogle(GoogleIdTokenCredential.createFrom(c.data).idToken, raw)
    return true
}
