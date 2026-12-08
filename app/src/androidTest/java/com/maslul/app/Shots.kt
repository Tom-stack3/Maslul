package com.maslul.app

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/**
 * Screenshots for pull requests: with the instrumentation argument `shots=true`, [take] saves the
 * screen as it is to the app's files, under shots/ (pull them with adb). Otherwise it does nothing.
 */
object Shots {
    private val on get() = InstrumentationRegistry.getArguments().getString("shots") == "true"

    fun take(name: String) {
        if (!on) return
        val inst = InstrumentationRegistry.getInstrumentation()
        inst.waitForIdleSync()
        Thread.sleep(800)
        val bitmap = inst.uiAutomation.takeScreenshot() ?: return
        val dir = File(inst.targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
