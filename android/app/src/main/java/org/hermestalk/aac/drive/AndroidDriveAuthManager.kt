package org.hermestalk.aac.drive

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class DriveAuthOutcome {
    data class Authorized(
        val accessToken: String,
        val pickedFileIds: List<String> = emptyList()
    ) : DriveAuthOutcome()

    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome()
}

interface DriveAuthProvider {
    val hasCachedSession: Boolean
    suspend fun requestAccessToken(forceRefresh: Boolean = false): DriveAuthOutcome
    suspend fun getSilentAccessTokenOrNull(): String?
    suspend fun requestPickerAuthorization(): DriveAuthOutcome
    fun parseAuthorizationIntent(data: Intent?): DriveAuthOutcome.Authorized
    suspend fun clearCachedToken()
    suspend fun disconnect()

    companion object {
        val NoOp: DriveAuthProvider = object : DriveAuthProvider {
            override val hasCachedSession: Boolean = false
            override suspend fun requestAccessToken(forceRefresh: Boolean): DriveAuthOutcome =
                throw DriveSyncError.NotAuthorized("Google Drive is not configured.")
            override suspend fun getSilentAccessTokenOrNull(): String? = null
            override suspend fun requestPickerAuthorization(): DriveAuthOutcome =
                throw DriveSyncError.NotAuthorized("Google Drive is not configured.")
            override fun parseAuthorizationIntent(data: Intent?): DriveAuthOutcome.Authorized =
                throw DriveSyncError.NotAuthorized("Google Drive is not configured.")
            override suspend fun clearCachedToken() = Unit
            override suspend fun disconnect() = Unit
        }
    }
}

/**
 * Play Services `AuthorizationClient` (`play-services-auth:22.0.0`) wrapper for `drive.file`
 * OAuth + native mobile Google Picker (`PICKER_OAUTH_TRIGGER` + `PICKER_ALLOW_MULTIPLE`).
 * Access tokens stay strictly in memory (never persisted to disk).
 */
class AndroidDriveAuthManager(
    context: Context,
    private val restClient: DriveRestClient = DriveRestClient()
) : DriveAuthProvider {

    private val authClient: AuthorizationClient = Identity.getAuthorizationClient(context.applicationContext)

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedAccount: Account? = null

    override val hasCachedSession: Boolean
        get() = !cachedToken.isNullOrBlank()

    override suspend fun requestAccessToken(forceRefresh: Boolean): DriveAuthOutcome {
        if (!forceRefresh) {
            cachedToken?.takeIf { it.isNotBlank() }?.let { token ->
                return DriveAuthOutcome.Authorized(accessToken = token)
            }
        } else {
            clearCachedToken()
        }

        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveConstants.DRIVE_FILE_SCOPE)))
            .build()

        val result = try {
            authClient.authorize(request).awaitResult()
        } catch (exc: Exception) {
            throw DriveSyncError.NotAuthorized("Google Drive authorization failed: ${exc.message}", exc)
        }
        return handleAuthorizationResult(result)
    }

    /**
     * Strictly non-interactive token lookup for background Drive metadata checks.
     * Returns `null` immediately whenever user consent/resolution is needed or auth fails,
     * guaranteeing zero UI prompts or interruptions over the AAC grid.
     */
    override suspend fun getSilentAccessTokenOrNull(): String? {
        cachedToken?.takeIf { it.isNotBlank() }?.let { return it }

        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveConstants.DRIVE_FILE_SCOPE)))
            .build()

        val result = runCatching { authClient.authorize(request).awaitResult() }.getOrNull()
            ?: return null
        if (result.hasResolution()) return null

        val token = result.accessToken?.trim().orEmpty()
        if (token.isEmpty()) return null
        cachedToken = token
        @Suppress("DEPRECATION") // Best-effort Account hint for revokeAccess on Disconnect.
        result.toGoogleSignInAccount()?.account?.let { cachedAccount = it }
        return token
    }

    override suspend fun requestPickerAuthorization(): DriveAuthOutcome {
        // Do NOT restrict PICKER_MIMETYPES so .obz files with generic MIME types stay selectable.
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveConstants.DRIVE_FILE_SCOPE)))
            .setOptOutIncludingGrantedScopes(true)
            .setPrompt(AuthorizationRequest.Prompt.CONSENT)
            .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_OAUTH_TRIGGER, "true")
            .addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_ALLOW_MULTIPLE, "true")
            .build()

        val result = try {
            authClient.authorize(request).awaitResult()
        } catch (exc: Exception) {
            throw DriveSyncError.NotAuthorized("Google Drive Picker failed to start: ${exc.message}", exc)
        }
        return handleAuthorizationResult(result)
    }

    override fun parseAuthorizationIntent(data: Intent?): DriveAuthOutcome.Authorized {
        if (data == null) {
            throw DriveSyncError.NotAuthorized("Google Drive authorization was cancelled.")
        }
        val result = try {
            authClient.getAuthorizationResultFromIntent(data)
        } catch (exc: Exception) {
            throw DriveSyncError.NotAuthorized("Could not read Google Drive authorization result: ${exc.message}", exc)
        }
        val token = result.accessToken?.trim().orEmpty()
        if (token.isEmpty()) {
            throw DriveSyncError.NotAuthorized("Google Drive did not return an access token.")
        }
        cachedToken = token
        @Suppress("DEPRECATION") // Used only as best-effort Account hint for revokeAccess on Disconnect.
        result.toGoogleSignInAccount()?.account?.let { cachedAccount = it }
        val pickedIds = parsePickedFileIds(result.tokenResponseParams?.getString(PARAM_PICKED_FILE_IDS))
        return DriveAuthOutcome.Authorized(accessToken = token, pickedFileIds = pickedIds)
    }

    override suspend fun clearCachedToken() {
        val tokenToClear = cachedToken
        cachedToken = null
        if (!tokenToClear.isNullOrBlank()) {
            runCatching {
                val req = ClearTokenRequest.builder().setToken(tokenToClear).build()
                authClient.clearToken(req).awaitResult()
            }
        }
    }

    override suspend fun disconnect() {
        val tokenToRevoke = cachedToken
        val accountToRevoke = cachedAccount
        cachedToken = null
        cachedAccount = null

        if (!tokenToRevoke.isNullOrBlank()) {
            runCatching { restClient.revokeToken(tokenToRevoke) }
            runCatching {
                val clearReq = ClearTokenRequest.builder().setToken(tokenToRevoke).build()
                authClient.clearToken(clearReq).awaitResult()
            }
        }
        if (accountToRevoke != null) {
            runCatching {
                val revokeReq = RevokeAccessRequest.builder()
                    .setAccount(accountToRevoke)
                    .setScopes(listOf(Scope(DriveConstants.DRIVE_FILE_SCOPE)))
                    .build()
                authClient.revokeAccess(revokeReq).awaitResult()
            }
        }
    }

    private fun handleAuthorizationResult(result: AuthorizationResult): DriveAuthOutcome {
        if (result.hasResolution()) {
            val pendingIntent = result.pendingIntent
                ?: throw DriveSyncError.NotAuthorized("Missing Google Drive authorization intent.")
            return DriveAuthOutcome.NeedsResolution(pendingIntent)
        }
        val token = result.accessToken?.trim().orEmpty()
        if (token.isEmpty()) {
            throw DriveSyncError.NotAuthorized("Google Drive returned an empty access token.")
        }
        cachedToken = token
        @Suppress("DEPRECATION") // Used only as best-effort Account hint for revokeAccess on Disconnect.
        result.toGoogleSignInAccount()?.account?.let { cachedAccount = it }
        val pickedIds = parsePickedFileIds(result.tokenResponseParams?.getString(PARAM_PICKED_FILE_IDS))
        return DriveAuthOutcome.Authorized(accessToken = token, pickedFileIds = pickedIds)
    }

    companion object {
        const val PARAM_PICKED_FILE_IDS: String = "picked_file_ids"

        internal fun parsePickedFileIds(raw: String?): List<String> =
            raw.orEmpty()
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { value ->
        if (cont.isActive) cont.resume(value)
    }
    addOnFailureListener { exc ->
        if (cont.isActive) cont.resumeWithException(exc)
    }
    addOnCanceledListener {
        if (cont.isActive) cont.cancel()
    }
}
