package com.anmol.voyage

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class WhatsNew(
    val version: String,
    val features: List<Item>,
    val fixes: List<Item>,
    val media: Media? = null,
) {
    @Serializable
    data class Item(
        val body: String,
        val title: String? = null,
        val icon: String? = null,
        val platforms: List<String>? = null,
    ) {
        val applies get() = platforms == null || "android" in platforms
    }

    @Serializable
    data class Media(val poster: String, val alt: String, val video: String? = null)

    fun pending(context: Context): Boolean {
        val seen = preferences(context).getString(KEY, null)
        if (seen == null) markSeen(context)
        return shouldShow(seen, version, BuildConfig.VERSION_NAME)
    }

    fun markSeen(context: Context) {
        val prefs = preferences(context)
        val previous = prefs.getString(KEY, null)
        if (previous == null || newer(version, previous)) prefs.edit { putString(KEY, version) }
    }

    companion object {
        private const val KEY = "lastSeenWhatsNewVersion"
        private fun preferences(context: Context) = context.getSharedPreferences("whats-new", Context.MODE_PRIVATE)

        private fun newer(version: String, other: String): Boolean {
            val a = version.split('.').map(String::toInt)
            val b = other.split('.').map(String::toInt)
            for (index in 0..2) {
                val left = a.getOrNull(index) ?: 0
                val right = b.getOrNull(index) ?: 0
                if (left != right) return left > right
            }
            return false
        }

        fun shouldShow(seen: String?, release: String, installed: String): Boolean =
            seen != null && newer(release, seen) && !newer(release, installed)

        // 1.16 predates announcements. A package update distinguishes a legacy install from a fresh one.
        @Suppress("DEPRECATION")
        private fun migrateExistingInstall(context: Context) {
            val prefs = preferences(context)
            if (prefs.contains(KEY)) return
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (info.lastUpdateTime > info.firstInstallTime) prefs.edit { putString(KEY, "1.16.0") }
        }

        fun load(context: Context): WhatsNew? = runCatching {
            migrateExistingInstall(context)
            val text = context.assets.open("whats-new/release.json").bufferedReader().use { it.readText() }
            Json.decodeFromString<WhatsNew>(text).takeIf {
                !newer(it.version, BuildConfig.VERSION_NAME) && (it.features + it.fixes).any(Item::applies)
            }
        }.getOrNull()
    }
}
