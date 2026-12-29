package com.anmol.voyage.state

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Which rendering of the world the Home tab shows — the iOS `ViewMode`.
 *
 * The default is [Globe], to match iOS. Unlike iOS, which starts every launch on the
 * globe, the choice is persisted here: on Android the process can be killed and
 * restored at any moment, and coming back to a different view than the one left
 * behind reads as a bug rather than a reset.
 */
@Serializable
enum class ViewMode {
    @SerialName("globe")
    Globe,

    @SerialName("map")
    Map,
}

/**
 * Earth texture style, shared by the globe and the flat map — the iOS
 * `GlobeStyle`, including its name, since iOS uses the one enum for both.
 *
 * Serialized names match the iOS raw values so a future sync feature reads the
 * same documents.
 *
 * @property textureAsset the style's image under `shared/data/` — the same file
 *   iOS bundles as `GlobeStyle.textureName`.
 * @property previewAsset its still in Settings, iOS's `GlobeStyle.previewName`.
 * @property productId the one-time purchase that unlocks it, the same ID in both stores.
 */
@Serializable
enum class GlobeStyle(val textureAsset: String, val previewAsset: String, val productId: String? = null) {
    @SerialName("stylized")
    Stylized("textures/stylized_earth_texture.jpg", "globe-previews/stylized.webp"),

    @SerialName("natural")
    Natural("textures/natural_earth_texture.jpg", "globe-previews/natural.webp"),

    @SerialName("realistic")
    Realistic("textures/earth_texture.jpg", "globe-previews/realistic.webp"),

    @SerialName("antique")
    Antique(
        "textures/antique_earth_texture.jpg",
        "globe-previews/antique.webp",
        productId = "com.anmol.voyage.style.antique",
    ),
}

/**
 * Appearance preference.
 *
 * In the order Settings offers them. [Daylight] is the default and follows the
 * sun: light by day and dark by night, whatever the system is set to — see
 * [com.anmol.voyage.state.Daylight]. iOS's `ThemeMode` has the same cases, order
 * and raw values; its older `isDarkMode` boolean migrates to [Light] or [Dark].
 */
@Serializable
enum class ThemeMode {
    @SerialName("daylight")
    Daylight,

    @SerialName("system")
    System,

    @SerialName("light")
    Light,

    @SerialName("dark")
    Dark;

    /**
     * Whether to use the dark scheme, given what the system is currently set to
     * and whether the sun is down.
     */
    fun isDark(systemInDarkTheme: Boolean, isNight: Boolean): Boolean = when (this) {
        System -> systemInDarkTheme
        Light -> false
        Dark -> true
        Daylight -> isNight
    }
}
