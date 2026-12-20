// CloudSignIn.kt

package com.mochyy.mochymusic.backup

import android.content.Context
import android.net.Uri
import com.mochyy.mochymusic.utils.Pkce
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** where a browser sign-in to dropbox or onedrive is, for the backup page */
sealed interface CloudLogin {
    data object Idle : CloudLogin
    data class InBrowser(val kind: CloudKind) : CloudLogin
    data class Finishing(val kind: CloudKind) : CloudLogin
    data class Failed(val problem: CloudProblem) : CloudLogin
}

/** signs in to dropbox, onedrive or google drive on their own page in the browser, then hands the answer back here */
@Singleton
class CloudSignIn @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accounts: CloudAccountStore,
    private val googleDriveConfig: GoogleDriveOAuthConfig,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingFile = File(context.noBackupFilesDir, PendingName)
    private val finishMutex = Mutex()
    @Volatile
    private var loopbackServer: GoogleDriveLoopbackServer? = null

    private val _login = MutableStateFlow<CloudLogin>(CloudLogin.Idle)
    val login: StateFlow<CloudLogin> = _login.asStateFlow()

    private val _hasPendingGoogleDriveLogin = MutableStateFlow(false)
    val hasPendingGoogleDriveLogin: StateFlow<Boolean> = _hasPendingGoogleDriveLogin.asStateFlow()

    val googleDriveCustomCredentials: StateFlow<OAuthCredentials?> get() = googleDriveConfig.customCredentials
    val hasBuildConfigGoogleDrive: Boolean get() = googleDriveConfig.hasBuildConfigCredentials

    init {
        scope.launch {
            _hasPendingGoogleDriveLogin.value = hasValidPendingGoogleDrive()
        }
    }

    fun isConfigured(kind: CloudKind): Boolean = when (kind) {
        CloudKind.GoogleDrive -> googleDriveConfig.effectiveCredentials().isConfigured
        else -> OAuthApp.of(kind)?.isConfigured == true
    }

    suspend fun saveGoogleDriveCredentials(clientId: String, clientSecret: String): Boolean =
        googleDriveConfig.saveCustom(clientId, clientSecret)

    suspend fun clearGoogleDriveCredentials() = googleDriveConfig.clearCustom()

    /** the page to send the user to; the check value and verifier go to disk first, since android may close mochy while the browser is in front */
    suspend fun loginUri(kind: CloudKind): Uri {
        val app = requireNotNull(OAuthApp.of(kind)) { "$kind doesn't sign in through the browser" }
        closeLoopback()
        val creds = if (app == OAuthApp.GoogleDrive) googleDriveConfig.awaitEffectiveCredentials() else app.defaultCredentials()
        require(creds.isConfigured) { "$kind OAuth client ID isn't configured" }
        val state = Pkce.randomCode(24)
        val verifier = Pkce.randomCode(64)
        val redirectUri = if (app == OAuthApp.GoogleDrive) {
            GoogleDriveLoopbackServer(scope) { url -> handleRedirectUrl(url) }
                .also { loopbackServer = it }
                .redirectUri
        } else {
            app.redirectUri
        }
        withContext(Dispatchers.IO) {
            pendingFile.writeText(
                JSONObject()
                    .put("kind", kind.name)
                    .put("state", state)
                    .put("verifier", verifier)
                    .put("redirectUri", redirectUri)
                    .put("createdAt", System.currentTimeMillis())
                    .toString(),
            )
        }
        if (app == OAuthApp.GoogleDrive) {
            _hasPendingGoogleDriveLogin.value = true
        }
        _login.value = CloudLogin.InBrowser(kind)
        return app.authorizeUri(state, Pkce.challengeOf(verifier), creds, redirectUri)
    }

    /** for the login activity, which closes straight away while this carries on */
    fun handleRedirect(redirect: Uri) {
        if (redirect.scheme == "mochy-backup" && redirect.host == "google-drive-done") return
        handleRedirectUrl(redirect.toString())
    }

    /** handles a callback URL from either the loopback server or manual clipboard paste */
    fun handleRedirectUrl(rawUrl: String): Boolean {
        val params = parseRedirectParams(rawUrl) ?: return false
        scope.launch { finish(params) }
        return true
    }

    /** back from the browser without an answer, the page goes back to its sign-in rows */
    fun cancelWaiting() {
        val current = _login.value as? CloudLogin.InBrowser ?: return
        _login.value = CloudLogin.Idle
        closeLoopback()
        if (current.kind != CloudKind.GoogleDrive) {
            scope.launch { runCatching { pendingFile.delete() } }
        }
    }

    fun dismissProblem() {
        if (_login.value is CloudLogin.Failed) _login.value = CloudLogin.Idle
    }

    private fun closeLoopback() {
        val server = loopbackServer
        loopbackServer = null
        server?.close()
    }

    private fun hasValidPendingGoogleDrive(): Boolean {
        val pending = runCatching {
            if (!pendingFile.exists()) return false
            JSONObject(pendingFile.readText())
        }.getOrNull() ?: return false
        if (pending.optString("kind") != CloudKind.GoogleDrive.name) return false
        val createdAt = pending.optLong("createdAt", 0L)
        return createdAt <= 0L || System.currentTimeMillis() - createdAt <= OAuthStateTtlMs
    }

    private suspend fun finish(params: RedirectParams) = finishMutex.withLock {
        if (!pendingFile.exists()) {
            // ignore late duplicate callbacks once a Google Drive loopback sign-in already completed
            if (accounts.current()?.kind == CloudKind.GoogleDrive && _login.value == CloudLogin.Idle) return@withLock
            _login.value = CloudLogin.Failed(CloudProblem.Expired)
            return@withLock
        }
        val pending = runCatching { JSONObject(pendingFile.readText()) }.getOrNull()
        val app = pending?.optString("kind")?.let { name -> OAuthApp.entries.find { it.kind.name == name } }
        val verifier = pending?.optString("verifier").orEmpty()
        val expectedState = pending?.optString("state").orEmpty()
        val createdAt = pending?.optLong("createdAt", 0L) ?: 0L
        val expired = createdAt > 0L && System.currentTimeMillis() - createdAt > OAuthStateTtlMs
        val givenState = params.state
        // a link that doesn't belong to the login we started is ignored without aborting an active sign-in
        if (app == null || verifier.isEmpty() || expectedState.isEmpty() || expired || givenState == null ||
            !MessageDigest.isEqual(expectedState.toByteArray(Charsets.UTF_8), givenState.toByteArray(Charsets.UTF_8))
        ) {
            if (expired) {
                closeLoopback()
                pendingFile.delete()
                _hasPendingGoogleDriveLogin.value = false
            }
            _login.value = CloudLogin.Failed(CloudProblem.Expired)
            return@withLock
        }
        closeLoopback()
        pendingFile.delete()
        _hasPendingGoogleDriveLogin.value = false
        val code = params.code
        if (code == null) {
            _login.value = CloudLogin.Failed(if (params.error == "access_denied") CloudProblem.Denied else CloudProblem.Busy)
            return@withLock
        }

        _login.value = CloudLogin.Finishing(app.kind)
        try {
            val creds = if (app == OAuthApp.GoogleDrive) googleDriveConfig.awaitEffectiveCredentials() else app.defaultCredentials()
            val savedRedirectUri = pending.optString("redirectUri").ifBlank { null }
            val tokens = app.exchange(code, verifier, creds, savedRedirectUri)
            val name = app.accountName(tokens.access)
            // the login being replaced is told to forget its token, so it doesn't linger on the provider's side
            accounts.current()?.let { old ->
                val oldApp = OAuthApp.of(old.kind) ?: return@let
                val token = if (oldApp == OAuthApp.GoogleDrive) old.refreshToken.ifEmpty { old.accessToken } else old.accessToken
                oldApp.revoke(token)
            }
            accounts.save(
                CloudAccount(
                    kind = app.kind,
                    name = name,
                    accessToken = tokens.access,
                    refreshToken = tokens.refresh.orEmpty(),
                    expiresAt = tokens.expiresAt,
                ),
            )
            _login.value = CloudLogin.Idle
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(Tag).w(e, "${app.kind} sign-in didn't finish")
            _login.value = CloudLogin.Failed((e as? CloudException)?.problem ?: if (e is IOException) CloudProblem.Offline else CloudProblem.Busy)
        }
    }

    private companion object {
        const val Tag = "CloudBackup"
        const val PendingName = "cloud_backup_login.json"
        const val OAuthStateTtlMs = 15 * 60_000L
    }
}
