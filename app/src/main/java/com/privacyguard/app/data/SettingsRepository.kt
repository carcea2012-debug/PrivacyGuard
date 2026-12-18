package com.privacyguard.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet

/**
 * Sursa unică de adevăr pentru setări, partajată de ecranul principal,
 * serviciul de overlay și Quick Settings Tile (toate rulează în același proces).
 *
 * Valorile sunt ținute într-un StateFlow (actualizare instantanee, fără I/O)
 * și salvate în SharedPreferences. În timpul tragerii unui glisor sau a mânerului
 * se actualizează doar memoria (persist = false), iar scrierea pe disc se face
 * o singură dată, la final, prin [persist].
 */
object SettingsRepository {

    private const val PREFS_NAME = "privacy_guard_settings"
    private const val KEY_MODE = "mode"
    private const val KEY_PATTERN = "pattern"
    private const val KEY_OPACITY = "opacity"
    private const val KEY_THICKNESS = "line_thickness_dp"
    private const val KEY_SPACING = "line_spacing_dp"
    private const val KEY_BAND_CENTER = "band_center"
    private const val KEY_BAND_HEIGHT = "band_height"
    private const val KEY_SHOW_HANDLE = "show_band_handle"

    private lateinit var prefs: SharedPreferences
    private val state = MutableStateFlow(OverlaySettings())

    val settings: StateFlow<OverlaySettings> = state.asStateFlow()

    val current: OverlaySettings get() = state.value

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        state.value = load()
    }

    fun update(persist: Boolean = true, transform: (OverlaySettings) -> OverlaySettings) {
        val updated = state.updateAndGet { transform(it).sanitized() }
        if (persist) save(updated)
    }

    fun persist() {
        if (::prefs.isInitialized) save(state.value)
    }

    private fun load(): OverlaySettings {
        val defaults = OverlaySettings()
        return OverlaySettings(
            mode = enumOrDefault(prefs.getString(KEY_MODE, null), defaults.mode),
            pattern = enumOrDefault(prefs.getString(KEY_PATTERN, null), defaults.pattern),
            opacity = prefs.getFloat(KEY_OPACITY, defaults.opacity),
            lineThicknessDp = prefs.getFloat(KEY_THICKNESS, defaults.lineThicknessDp),
            lineSpacingDp = prefs.getFloat(KEY_SPACING, defaults.lineSpacingDp),
            bandCenter = prefs.getFloat(KEY_BAND_CENTER, defaults.bandCenter),
            bandHeight = prefs.getFloat(KEY_BAND_HEIGHT, defaults.bandHeight),
            showBandHandle = prefs.getBoolean(KEY_SHOW_HANDLE, defaults.showBandHandle),
        ).sanitized()
    }

    private fun save(s: OverlaySettings) {
        if (!::prefs.isInitialized) return
        // edit {} din core-ktx folosește apply(): scriere asincronă, fără a bloca UI-ul.
        prefs.edit {
            putString(KEY_MODE, s.mode.name)
            putString(KEY_PATTERN, s.pattern.name)
            putFloat(KEY_OPACITY, s.opacity)
            putFloat(KEY_THICKNESS, s.lineThicknessDp)
            putFloat(KEY_SPACING, s.lineSpacingDp)
            putFloat(KEY_BAND_CENTER, s.bandCenter)
            putFloat(KEY_BAND_HEIGHT, s.bandHeight)
            putBoolean(KEY_SHOW_HANDLE, s.showBandHandle)
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        if (name == null) default
        else enumValues<T>().firstOrNull { it.name == name } ?: default
}
