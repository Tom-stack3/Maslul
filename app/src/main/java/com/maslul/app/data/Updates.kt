package com.maslul.app.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Environment
import androidx.core.content.ContextCompat
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File

/** The newest release on GitHub, with its APK. */
data class Release(val version: String, val apkName: String, val apkUrl: String)

/**
 * "Update to the latest version": asks GitHub for the latest release, downloads its APK with the
 * system's DownloadManager (so it carries on, with a notification, if the user leaves the app)
 * and opens the installer when it is in.
 */
object Updates {
    private const val LATEST = "https://api.github.com/repos/Tom-stack3/Maslul/releases/latest"
    private const val APK_TYPE = "application/vnd.android.package-archive"

    @Serializable
    private data class GhRelease(
        @SerialName("tag_name") val tag: String,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val assets: List<GhAsset> = emptyList(),
    )

    @Serializable
    private data class GhAsset(val name: String, @SerialName("browser_download_url") val url: String)

    /** The release in GitHub's "latest release" JSON, or null when it has no APK. */
    fun parse(json: String): Release? {
        val r = AppJson.decodeFromString<GhRelease>(json)
        if (r.draft || r.prerelease) return null
        val apk = r.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) } ?: return null
        return Release(r.tag.removePrefix("v").removePrefix("V"), apk.name, apk.url)
    }

    /** Whether version [latest] is newer than [current], comparing "1.3.10" by number, not text. */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(latest)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    suspend fun latest(): Release? =
        parse(Http.getString(LATEST.toHttpUrl(), mapOf("Accept" to "application/vnd.github+json")))

    /** Starts the download; the installer opens once it is done, if Maslul is still running. */
    fun download(context: Context, release: Release, title: String) {
        val app = context.applicationContext
        val dir = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        // DownloadManager would save a second copy as "name-1.apk"; start clean.
        dir?.listFiles { f -> f.name.endsWith(".apk") }?.forEach(File::delete)
        val dm = app.getSystemService(DownloadManager::class.java)
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(release.apkUrl))
                .setTitle(title)
                .setMimeType(APK_TYPE)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, release.apkName),
        )
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                app.unregisterReceiver(this)
                val uri = dm.getUriForDownloadedFile(id) ?: return
                runCatching {
                    app.startActivity(
                        Intent(Intent.ACTION_VIEW).setDataAndType(uri, APK_TYPE)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_EXPORTED)
    }
}
