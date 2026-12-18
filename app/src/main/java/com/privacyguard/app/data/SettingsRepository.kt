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
    private const val KEY_ZONE_SHAPE = "zone_shape"
    private const val KEY_ZONE_RECT = "zone_rect"
    private const val KEY_ZONE_PATH = "zone_path"
    private const val KEY_SHOW_ZONE_BUTTON = "show_zone_button"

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
            zoneShape = enumOrDefault(prefs.getString(KEY_ZONE_SHAPE, null), defaults.zoneShape),
            zoneRect = decodeRect(prefs.getString(KEY_ZONE_RECT, null)) ?: defaults.zoneRect,
            zonePath = decodePoints(prefs.getString(KEY_ZONE_PATH, null)),
            showZoneButton = prefs.getBoolean(KEY_SHOW_ZONE_BUTTON, defaults.showZoneButton),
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
            putString(KEY_ZONE_SHAPE, s.zoneShape.name)
            putString(KEY_ZONE_RECT, encodeRect(s.zoneRect))
            putString(KEY_ZONE_PATH, encodePoints(s.zonePath))
            putBoolean(KEY_SHOW_ZONE_BUTTON, s.showZoneButton)
        }
    }

    // Format text simplu, independent de limba sistemului (Float.toString folosește „.”).
    private fun encodeRect(r: NormRect): String = "${r.left},${r.top},${r.right},${r.bottom}"

    private fun decodeRect(value: String?): NormRect? {
        val parts = value?.split(',')?.mapNotNull { it.toFloatOrNull() } ?: return null
        return if (parts.size == 4) NormRect(parts[0], parts[1], parts[2], parts[3]) else null
    }

    private fun encodePoints(points: List<NormPoint>): String =
        points.joinToString(";") { "${it.x},${it.y}" }

    private fun decodePoints(value: String?): List<NormPoint> {
        if (value.isNullOrEmpty()) return emptyList()
        return value.split(';').mapNotNull { pair ->
            val xy = pair.split(',')
            val x = xy.getOrNull(0)?.toFloatOrNull()
            val y = xy.getOrNull(1)?.toFloatOrNull()
            if (xy.size == 2 && x != null && y != null) {
                NormPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
            } else {
                null
            }
        }.take(OverlaySettings.MAX_PATH_POINTS)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        if (name == null) default
        else enumValues<T>().firstOrNull { it.name == name } ?: default
}
