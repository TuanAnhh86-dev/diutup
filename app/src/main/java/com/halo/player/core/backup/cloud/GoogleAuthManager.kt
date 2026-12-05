package com.halo.player.core.backup.cloud

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.halo.player.BuildConfig
import com.halo.player.core.datastore.HaloPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

sealed interface DriveAuthOutcome {
    data class Authorized(
        val accessToken: String,
        val account: GoogleAccountInfo? = null
    ) : DriveAuthOutcome

    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome

    data object Cancelled : DriveAuthOutcome

    data class Error(val message: String) : DriveAuthOutcome
}

@Singleton
class GoogleAuthManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val preferences: HaloPreferences
) {
    val googleAccountFlow: Flow<GoogleAccountInfo?> = preferences.googleAccountFlow
    val lastCloudSyncAtFlow: Flow<Long> = preferences.lastCloudSyncAtFlow

    /**
     * One-tap Google sign-in via Credential Manager followed by Drive AppData authorization.
     * Falls back cleanly to AuthorizationClient if GOOGLE_WEB_CLIENT_ID is empty or no credential is saved.
     */
    suspend fun signInAndAuthorizeDrive(activityContext: Context): DriveAuthOutcome {
        val uiContext = activityContext.findActivity() ?: activityContext
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()

        if (webClientId.isNotEmpty()) {
            val credentialManager = CredentialManager.create(uiContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            try {
                val result = credentialManager.getCredential(
                    context = uiContext,
                    request = request
                )
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val accountInfo = GoogleAccountInfo(
                        email = googleCredential.id,
                        displayName = googleCredential.displayName,
                        photoUrl = googleCredential.profilePictureUri?.toString()
                    )
                    preferences.setGoogleAccount(accountInfo)
                }
            } catch (_: GetCredentialCancellationException) {
                return DriveAuthOutcome.Cancelled
            } catch (_: NoCredentialException) {
                // No saved Google account credential on Credential Manager; fall through to AuthorizationClient.
            } catch (_: GoogleIdTokenParsingException) {
                return DriveAuthOutcome.Error("Không thể đọc thông tin tài khoản Google.")
            } catch (_: GetCredentialException) {
                // Fall back to AuthorizationClient (handles Web Client ID mismatch / Play Services fallback cleanly)
            }
        }

        return authorizeDriveAppData(uiContext)
    }

    /**
     * Obtains an OAuth2 access token for the hidden Drive appDataFolder scope.
     * Returns immediately with no UI if the user already granted permission.
     */
    suspend fun authorizeDriveAppData(uiContext: Context = appContext): DriveAuthOutcome {
        val client = Identity.getAuthorizationClient(uiContext)
        val authRequest = AuthorizationRequest.Builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .build()

        return suspendCancellableCoroutine { continuation ->
            client.authorize(authRequest)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) {
                        continuation.resume(mapAuthorizationResult(result))
                    }
                }
                .addOnFailureListener { exception ->
                    if (continuation.isActive) {
                        continuation.resume(DriveAuthOutcome.Error(formatAuthException(exception)))
                    }
                }
        }.also { outcome ->
            if (outcome is DriveAuthOutcome.Authorized && outcome.account != null) {
                preferences.setGoogleAccount(outcome.account)
            }
        }
    }

    suspend fun handleAuthorizationIntentResult(
        resultCode: Int,
        data: Intent?
    ): DriveAuthOutcome {
        if (resultCode != Activity.RESULT_OK || data == null) {
            return DriveAuthOutcome.Cancelled
        }

        return try {
            val authResult = Identity.getAuthorizationClient(appContext)
                .getAuthorizationResultFromIntent(data)
            val outcome = mapAuthorizationResult(authResult)
            if (outcome is DriveAuthOutcome.Authorized && outcome.account != null) {
                preferences.setGoogleAccount(outcome.account)
            }
            outcome
        } catch (e: Exception) {
            DriveAuthOutcome.Error(formatAuthException(e))
        }
    }

    suspend fun ensureStoredAccountProfile(fallbackAccount: GoogleAccountInfo?) {
        val current = preferences.googleAccountFlow.first()
        if (current == null || current.email == PLACEHOLDER_ACCOUNT_EMAIL) {
            val resolved = fallbackAccount ?: GoogleAccountInfo(
                email = PLACEHOLDER_ACCOUNT_EMAIL,
                displayName = "Tài khoản Google",
                photoUrl = null
            )
            preferences.setGoogleAccount(resolved)
        }
    }

    suspend fun signOut() {
        runCatching {
            val credentialManager = CredentialManager.create(appContext)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }
        preferences.setGoogleAccount(null)
        preferences.setLastCloudSyncAt(0L)
    }

    private fun mapAuthorizationResult(result: AuthorizationResult): DriveAuthOutcome {
        if (result.hasResolution()) {
            val pendingIntent = result.pendingIntent
                ?: return DriveAuthOutcome.Error("Không thể mở hộp thoại cấp quyền Google Drive.")
            return DriveAuthOutcome.NeedsResolution(pendingIntent)
        }

        val accessToken = result.accessToken
        if (accessToken.isNullOrBlank()) {
            return DriveAuthOutcome.Error("Không nhận được Access Token Google Drive.")
        }

        val googleAccount = result.toGoogleSignInAccount()
        val accountInfo = googleAccount?.email?.takeIf { it.isNotBlank() }?.let { email ->
            GoogleAccountInfo(
                email = email,
                displayName = googleAccount.displayName,
                photoUrl = googleAccount.photoUrl?.toString()
            )
        }
        return DriveAuthOutcome.Authorized(
            accessToken = accessToken,
            account = accountInfo
        )
    }

    private fun formatAuthException(exception: Exception): String {
        val statusCode = (exception as? ApiException)?.statusCode
        val webClientMissing = BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()
        return when {
            statusCode != null && webClientMissing ->
                "Chưa cấu hình GOOGLE_WEB_CLIENT_ID trong local.properties hoặc Google Cloud OAuth cho SHA-1 hiện tại (mã lỗi $statusCode)."
            statusCode == 16 || statusCode == 12501 ->
                "Đã hủy cấp quyền Google Drive."
            !exception.localizedMessage.isNullOrBlank() ->
                exception.localizedMessage ?: "Đăng nhập Google thất bại."
            else -> "Đăng nhập Google thất bại. Vui lòng thử lại."
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val PLACEHOLDER_ACCOUNT_EMAIL = "Đã liên kết Google Drive"
    }
}
