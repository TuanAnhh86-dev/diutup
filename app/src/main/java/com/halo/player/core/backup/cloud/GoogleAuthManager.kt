package com.halo.player.core.backup.cloud

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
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
     * Single-step Google sign-in and Drive AppData authorization via Play Services AuthorizationClient.
     * Shows the standard Google Account & permission picker cleanly without Credential Manager Passkey sheets.
     */
    suspend fun signInAndAuthorizeDrive(activityContext: Context): DriveAuthOutcome {
        val uiContext = activityContext.findActivity() ?: activityContext
        return authorizeDriveScopes(
            uiContext = uiContext,
            scopes = listOf(Scope(DRIVE_APPDATA_SCOPE), Scope(DRIVE_FULL_SCOPE))
        )
    }

    /**
     * Obtains an OAuth2 access token for the hidden Drive appDataFolder scope.
     * Returns immediately with no UI if the user already granted permission.
     */
    suspend fun authorizeDriveAppData(uiContext: Context = appContext): DriveAuthOutcome {
        return authorizeDriveScopes(
            uiContext = uiContext,
            scopes = listOf(Scope(DRIVE_APPDATA_SCOPE))
        )
    }

    /**
     * Obtains an OAuth2 access token covering both AppData backup and My Drive
     * (`https://www.googleapis.com/auth/drive`) so Play It can read and update
     * `playit_sync_queue.json` created by external tools / Edge Extension.
     */
    suspend fun authorizeDriveFullAccess(uiContext: Context = appContext): DriveAuthOutcome {
        return authorizeDriveScopes(
            uiContext = uiContext,
            scopes = listOf(Scope(DRIVE_APPDATA_SCOPE), Scope(DRIVE_FULL_SCOPE))
        )
    }

    private suspend fun authorizeDriveScopes(
        uiContext: Context,
        scopes: List<Scope>
    ): DriveAuthOutcome {
        val client = Identity.getAuthorizationClient(uiContext)
        val authRequest = AuthorizationRequest.Builder()
            .setRequestedScopes(scopes)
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
        if (fallbackAccount != null && fallbackAccount.email.isNotBlank()) {
            val resolved = if (current != null && current.email.equals(fallbackAccount.email, ignoreCase = true)) {
                GoogleAccountInfo(
                    email = current.email,
                    displayName = fallbackAccount.displayName?.takeIf { it.isNotBlank() } ?: current.displayName,
                    photoUrl = fallbackAccount.photoUrl?.takeIf { it.isNotBlank() } ?: current.photoUrl
                )
            } else {
                fallbackAccount
            }
            preferences.setGoogleAccount(resolved)
        } else if (current == null) {
            preferences.setGoogleAccount(
                GoogleAccountInfo(
                    email = PLACEHOLDER_ACCOUNT_EMAIL,
                    displayName = "Tài khoản Google",
                    photoUrl = null
                )
            )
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
        return when (statusCode) {
            10 -> "Lỗi cấu hình OAuth (mã 10). Vui lòng kiểm tra SHA-1 và package com.halo.player trên Google Cloud Console."
            403, 12500 -> "Không có quyền truy cập Drive (mã $statusCode). Kiểm tra Google Drive API và danh sách Test users."
            7 -> "Lỗi kết nối mạng. Vui lòng kiểm tra Internet và thử lại."
            16, 12501 -> "Đã hủy đăng nhập hoặc cấp quyền Google Drive."
            8 -> "Lỗi tạm thời từ Google Play Services (mã 8). Vui lòng thử lại."
            null -> exception.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Đăng nhập Google thất bại. Vui lòng thử lại."
            else -> "Lỗi xác thực Google (mã $statusCode). Vui lòng thử lại."
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val DRIVE_FULL_SCOPE = "https://www.googleapis.com/auth/drive"
        private const val PLACEHOLDER_ACCOUNT_EMAIL = "Đã liên kết Google Drive"
    }
}
