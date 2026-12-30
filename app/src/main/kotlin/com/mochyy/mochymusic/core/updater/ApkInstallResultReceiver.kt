package com.mochyy.mochymusic.core.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import timber.log.Timber

class ApkInstallResultReceiver : BroadcastReceiver() {

    data class InstallFailure(val status: Int, val message: String?)

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    runCatching {
                        context.startActivity(confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure {
                        Timber.w(it, "Failed to launch PackageInstaller confirmation UI")
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Timber.w("PackageInstaller status=%d msg=%s", status, message)
                _failures.tryEmit(InstallFailure(status = status, message = message))
            }
        }
    }

    companion object {
        const val ActionInstallResult = "com.mochyy.mochymusic.action.APK_INSTALL_RESULT"

        private val _failures = MutableSharedFlow<InstallFailure>(extraBufferCapacity = 4)
        val failures: SharedFlow<InstallFailure> = _failures.asSharedFlow()
    }
}
