package com.maslul.app

import com.maslul.app.data.Release
import com.maslul.app.data.Updates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test
    fun newerByNumber() {
        assertTrue(Updates.isNewer("1.3.2", "1.3.1"))
        assertTrue(Updates.isNewer("1.4.0", "1.3.9"))
        assertTrue(Updates.isNewer("1.3.10", "1.3.9"))
        assertTrue(Updates.isNewer("2.0", "1.9.9"))
        assertTrue(Updates.isNewer("1.3.1.1", "1.3.1"))
        assertFalse(Updates.isNewer("1.3.1", "1.3.1"))
        assertFalse(Updates.isNewer("1.3.0", "1.3.1"))
        assertFalse(Updates.isNewer("1.3", "1.3.0"))
        // A debug or locally tagged build of the same version is not behind.
        assertFalse(Updates.isNewer("1.3.1", "1.3.1-debug"))
    }

    @Test
    fun parsesTheApk() {
        val json = """
            {"tag_name":"v1.4.0","name":"v1.4.0","draft":false,"prerelease":false,
             "assets":[
               {"name":"notes.txt","browser_download_url":"https://example.com/notes.txt"},
               {"name":"Maslul-v1.4.0.apk","browser_download_url":"https://example.com/Maslul-v1.4.0.apk","size":123}
             ]}
        """.trimIndent()
        assertEquals(
            Release("1.4.0", "Maslul-v1.4.0.apk", "https://example.com/Maslul-v1.4.0.apk"),
            Updates.parse(json),
        )
    }

    @Test
    fun noApkNoRelease() {
        assertNull(Updates.parse("""{"tag_name":"v1.4.0","assets":[]}"""))
        assertNull(Updates.parse("""{"tag_name":"v1.4.0","prerelease":true,
            "assets":[{"name":"a.apk","browser_download_url":"https://example.com/a.apk"}]}"""))
    }
}
