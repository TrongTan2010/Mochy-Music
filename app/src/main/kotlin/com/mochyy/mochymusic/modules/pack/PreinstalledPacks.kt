// the packs that come inside mochy's own apk: they go in on the first start and again when an update brings a newer copy

package com.mochyy.mochymusic.modules.pack

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import timber.log.Timber

internal object PreinstalledPacks {

    private val AssetPaths = listOf(
        "packs/mochy-essentials.mochypck",
        "packs/mochy-spotify.mochypck",
        "packs/mochy-soundcloud.mochypck",
    )

    // the apk install this was last looked at for, so a normal start doesn't copy and hash bundled packs again
    private const val CheckedKey = "preinstalled_checked_for"

    /** the bundled packs that should go in now: missing, or an older preinstalled copy; never over a copy someone added themselves */
    fun due(context: Context, prefs: SharedPreferences): List<PreparedPack> {
        val stamp = installStamp(context)
        if (stamp == 0L || prefs.getLong(CheckedKey, 0L) == stamp) return emptyList()
        val saved = MochyPackManager.savedPacks(prefs)
        val savedIds = saved.map { it.packId }.toSet()
        val result = mutableListOf<PreparedPack>()
        for (assetPath in AssetPaths) {
            if (runCatching { context.assets.open(assetPath).close() }.isFailure) continue
            val prepared = when (val outcome = MochyPackManager.checkPreinstalled(context, assetPath, savedIds)) {
                is PackCheckOutcome.Ready -> outcome.prepared
                is PackCheckOutcome.Invalid -> {
                    Timber.w("The preinstalled pack %s didn't pass its checks: %s", assetPath, outcome.reason)
                    continue
                }
            }
            val current = saved.firstOrNull { it.packId == prepared.index.packId }
            val newerOfficial = current != null && current.official && compareVersions(prepared.index.version, current.version) > 0
            val wanted = current == null ||
                (current.preinstalled && !current.packSha256.equals(prepared.packSha256, ignoreCase = true)) ||
                newerOfficial
            if (wanted) {
                result += prepared
            } else {
                prepared.stagedFile.delete()
            }
        }
        if (result.isEmpty()) markChecked(context, prefs)
        return result
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val diff = pa.getOrElse(i) { 0 }.compareTo(pb.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    /** called once the pack is in, so the next start skips the check */
    fun markChecked(context: Context, prefs: SharedPreferences) {
        prefs.edit { putLong(CheckedKey, installStamp(context)) }
    }

    // changes on every install and update of the apk, debug builds included, unlike the version code
    private fun installStamp(context: Context): Long = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    }.getOrDefault(0L)
}
