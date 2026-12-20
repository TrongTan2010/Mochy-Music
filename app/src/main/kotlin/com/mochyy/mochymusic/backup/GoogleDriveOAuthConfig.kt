// GoogleDriveOAuthConfig.kt

package com.mochyy.mochymusic.backup

import android.content.Context
import com.mochyy.mochymusic.BuildConfig
import com.mochyy.mochymusic.modules.security.SecretGuard
import com.mochyy.mochymusic.utils.SecretVault
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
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
import javax.inject.Inject
import javax.inject.Singleton

/** OAuth client credentials used by browser PKCE cloud backup flows. */
data class OAuthCredentials(
    val clientId: String,
    val clientSecret: String = "",
) {
    val isConfigured: Boolean get() = clientId.isNotBlank()
}

/** stores optional user-supplied Google Drive Desktop OAuth credentials in no_backup, sealed with SecretVault */
@Singleton
class GoogleDriveOAuthConfig @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val file = File(context.noBackupFilesDir, FileName)
    private val writing = Mutex()
    private val loaded = CompletableDeferred<Unit>()
    private val _customCredentials = MutableStateFlow<OAuthCredentials?>(null)
    val customCredentials: StateFlow<OAuthCredentials?> = _customCredentials.asStateFlow()

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val found = read()
            _customCredentials.value = found
            syncGuard(found)
            loaded.complete(Unit)
        }
    }

    val hasBuildConfigCredentials: Boolean get() = BuildConfig.GOOGLE_DRIVE_CLIENT_ID.isNotBlank()

    fun buildConfigCredentials(): OAuthCredentials = OAuthCredentials(
        clientId = BuildConfig.GOOGLE_DRIVE_CLIENT_ID.trim(),
        clientSecret = BuildConfig.GOOGLE_DRIVE_CLIENT_SECRET.trim(),
    )

    fun effectiveCredentials(): OAuthCredentials =
        _customCredentials.value?.takeIf { it.isConfigured } ?: buildConfigCredentials()

    /** awaits initial disk load so cold-started scheduled backup workers see saved custom credentials */
    suspend fun awaitEffectiveCredentials(): OAuthCredentials {
        loaded.await()
        return effectiveCredentials()
    }

    suspend fun saveCustom(clientId: String, clientSecret: String): Boolean {
        val normalizedId = normalizeClientId(clientId)
        val normalizedSecret = clientSecret.trim()
        if (!isValidGoogleClientId(normalizedId)) return false
        val creds = OAuthCredentials(clientId = normalizedId, clientSecret = normalizedSecret)
        withContext(Dispatchers.IO) {
            loaded.await()
            writing.withLock {
                writeSealed(creds)
                _customCredentials.value = creds
                syncGuard(creds)
            }
        }
        return true
    }

    suspend fun clearCustom() = withContext(Dispatchers.IO) {
        loaded.await()
        writing.withLock {
            file.delete()
            _customCredentials.value = null
            syncGuard(null)
        }
    }

    private fun read(): OAuthCredentials? = runCatching {
        if (!file.exists()) return null
        val raw = file.readText().trim()
        val opened = SecretVault.open(raw, SecretVault.CloudBackupDomain) ?: return null
        val json = JSONObject(opened)
        val id = normalizeClientId(json.optString("clientId"))
        if (!isValidGoogleClientId(id)) return null
        val creds = OAuthCredentials(clientId = id, clientSecret = json.optString("clientSecret").trim())
        if (SecretVault.needsUpgrade(raw)) writeSealed(creds)
        creds
    }.onFailure { Timber.tag(Tag).w(it, "Couldn't read Google Drive OAuth config") }.getOrNull()

    private fun writeSealed(creds: OAuthCredentials) {
        val payload = JSONObject()
            .put("clientId", creds.clientId)
            .put("clientSecret", creds.clientSecret)
            .toString()
        val sealed = SecretVault.seal(payload, SecretVault.CloudBackupDomain)
        val temp = File(file.path + ".tmp")
        temp.writeText(sealed)
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }

    private fun syncGuard(creds: OAuthCredentials?) {
        val secret = creds?.clientSecret.orEmpty()
        if (secret.isBlank()) {
            SecretGuard.clear(GuardKey)
        } else {
            SecretGuard.register(GuardKey, secret)
        }
    }

    companion object {
        const val GoogleClientIdSuffix = ".apps.googleusercontent.com"
        private const val Tag = "CloudBackup"
        private const val FileName = "google_drive_oauth.json"
        private const val GuardKey = "cloud_google_oauth"
        private val PrefixPattern = Regex("^[A-Za-z0-9._-]+$")

        fun normalizeClientId(raw: String): String = raw.trim()

        fun isValidGoogleClientId(raw: String): Boolean {
            val trimmed = normalizeClientId(raw)
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
            if (!trimmed.endsWith(GoogleClientIdSuffix)) return false
            val prefix = trimmed.removeSuffix(GoogleClientIdSuffix)
            return prefix.length >= 6 && PrefixPattern.matches(prefix)
        }
    }
}
