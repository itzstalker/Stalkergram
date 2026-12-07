package com.exteragram.messenger.plugins

import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import java.io.File
import java.io.IOException

/**
 * Plugins shipped inside the APK (src/full/assets). Each one is copied into
 * [PluginsController.pluginsDir] exactly once and enabled, then left alone:
 * the user can disable, re-enable, update or delete it like any other plugin.
 */
object BundledPlugins {
    private class Entry(val id: String, val asset: String)

    private val ENTRIES = listOf(
        Entry("ios_profile_v2", "ios_profile_v2.plugin")
    )

    private const val INSTALLED_PREFIX = "bundled_plugin_installed_"

    /** Runs on the plugins queue, before PythonPluginsEngine.loadPlugins(). */
    @JvmStatic
    fun installMissing(controller: PluginsController) {
        for (entry in ENTRIES) {
            try {
                install(controller, entry)
            } catch (t: Throwable) {
                // No marker is written on failure, so the next launch retries.
                FileLog.e("Failed to install bundled plugin ${entry.id}", t)
            }
        }
    }

    @Throws(IOException::class)
    private fun install(controller: PluginsController, entry: Entry) {
        val prefs = controller.preferences
        val markerKey = INSTALLED_PREFIX + entry.id
        if (prefs.getBoolean(markerKey, false)) return

        val dir = controller.pluginsDir
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Cannot create plugins directory: ${dir.absolutePath}")
        }

        val target = File(dir, entry.id + ".py")
        if (target.exists()) {
            // Already present (installed by the user): keep file, settings and
            // enabled state untouched, just remember that we have handled it.
            prefs.edit().putBoolean(markerKey, true).commit()
            return
        }

        // ".py.tmp" does not end with ".py", so loadPlugins() never picks it up.
        val tmp = File(dir, entry.id + ".py.tmp")
        try {
            ApplicationLoader.applicationContext.assets.open(entry.asset).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (tmp.length() == 0L) throw IOException("Bundled asset ${entry.asset} is empty")
            if (!tmp.renameTo(target)) throw IOException("Cannot move ${tmp.name} to ${target.name}")
        } finally {
            if (tmp.exists()) tmp.delete()
        }

        // One synchronous write: enabled flag and marker land together.
        prefs.edit()
            .putBoolean(PluginsController.PREF_PLUGIN_ENABLED_KEY_PREFIX + entry.id, true)
            .putBoolean(markerKey, true)
            .commit()
    }
}
