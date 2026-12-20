package com.mochyy.mochymusic.backup

import android.content.Context
import com.mochyy.mochymusic.backup.drive.GoogleDriveBackup
import com.mochyy.mochymusic.backup.drive.GoogleDriveBackupException
import com.mochyy.mochymusic.backup.drive.GoogleDriveBackupFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

internal class GoogleDriveCloud internal constructor(
    private val fetchToken: suspend () -> String,
    private val renewToken: (suspend (rejectedToken: String) -> String)?,
    private val driveFactory: (accessToken: () -> String) -> GoogleDriveBackup = { GoogleDriveBackup(it) },
) : BackupCloud {
    constructor(session: OAuthSession) : this(
        fetchToken = session::accessToken,
        renewToken = session::renewAfterUnauthorized,
    )

    override suspend fun upload(file: File, name: String, onProgress: (Float) -> Unit) {
        withDrive { upload(file, name, onProgress) }
    }

    override suspend fun list(): List<CloudBackupFile> = withDrive {
        list().map { CloudBackupFile(it.id, it.name, it.bytes, it.modifiedAt) }
    }

    override suspend fun download(backup: CloudBackupFile, into: File, onProgress: (Float) -> Unit) {
        withDrive { download(backup.driveFile(), into, onProgress) }
    }

    override suspend fun delete(backup: CloudBackupFile) {
        withDrive { delete(backup.driveFile()) }
    }

    private fun CloudBackupFile.driveFile() = GoogleDriveBackupFile(id, name, bytes, modifiedAt)

    private suspend fun <T> withDrive(action: GoogleDriveBackup.() -> T): T =
        executeWithDriveRetry(fetchToken, renewToken) { token ->
            runInterruptible(Dispatchers.IO) { driveFactory { token }.action() }
        }

    companion object {
        fun fromPlayServices(context: Context, email: String): GoogleDriveCloud =
            GoogleDriveCloud(
                fetchToken = { GoogleDriveSignIn.token(context, email) },
                renewToken = null,
            )

        internal suspend fun <T> executeWithDriveRetry(
            fetchToken: suspend () -> String,
            renewToken: (suspend (rejectedToken: String) -> String)?,
            run: suspend (token: String) -> T,
        ): T {
            val token = fetchToken()
            return try {
                run(token)
            } catch (e: GoogleDriveBackupException) {
                if (e.statusCode == 401 && renewToken != null) {
                    val fresh = renewToken(token)
                    try {
                        run(fresh)
                    } catch (retryError: GoogleDriveBackupException) {
                        throw mapException(retryError)
                    }
                } else {
                    throw mapException(e)
                }
            }
        }

        internal fun mapException(e: GoogleDriveBackupException): CloudException {
            val problem = when (e.statusCode) {
                401 -> CloudProblem.SignedOut
                403 -> when (e.reason) {
                    "storageQuotaExceeded" -> CloudProblem.Full
                    "rateLimitExceeded", "userRateLimitExceeded" -> CloudProblem.Busy
                    else -> CloudProblem.Denied
                }
                404 -> CloudProblem.NotFound
                408, 429, in 500..599 -> CloudProblem.Busy
                else -> CloudProblem.Denied
            }
            return CloudException(problem, e)
        }
    }
}
