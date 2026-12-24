package com.maslul.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl

/** The newest release on GitHub, with its APK. */
data class Release(val version: String, val apkName: String, val apkUrl: String)

/**
 * "Update to the latest version": asks GitHub for the latest release. The APK itself is opened in
 * the browser, which downloads it and installs it with the permission it already has for that.
 */
object Updates {
    private const val LATEST = "https://api.github.com/repos/Tom-stack3/Maslul/releases/latest"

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
}
