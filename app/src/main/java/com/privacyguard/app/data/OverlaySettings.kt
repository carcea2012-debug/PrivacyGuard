package com.privacyguard.app.data

import androidx.annotation.StringRes
import com.privacyguard.app.R
import kotlin.math.max
import kotlin.math.min

/** Modurile de protecție disponibile. */
enum class ProtectionMode(
    @StringRes val labelRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    PATTERN(R.string.mode_pattern, R.string.mode_pattern_short, R.string.mode_pattern_desc),
    CURTAIN(R.string.mode_curtain, R.string.mode_curtain_short, R.string.mode_curtain_desc),
    SPOTLIGHT(R.string.mode_spotlight, R.string.mode_spotlight_short, R.string.mode_spotlight_desc),
    DIM(R.string.mode_dim, R.string.mode_dim_short, R.string.mode_dim_desc),
}

/** Variantele modului „Grilă / Dungi”. */
enum class PatternType(@StringRes val labelRes: Int) {
    VERTICAL_STRIPES(R.string.pattern_vertical),
    HORIZONTAL_STRIPES(R.string.pattern_horizontal),
    GRID(R.string.pattern_grid),
    DOTS(R.string.pattern_dots),
}

/** Forma zonei desenate de utilizator în modul „Zonă desenată”. */
enum class ZoneShape(@StringRes val labelRes: Int) {
    RECTANGLE(R.string.zone_shape_rect),
    FREEHAND(R.string.zone_shape_free),
}

/** Punct exprimat în fracțiuni din lățimea / înălțimea ecranului (0..1). */
data class NormPoint(val x: Float, val y: Float)

/** Dreptunghi exprimat în fracțiuni din lățimea / înălțimea ecranului (0..1). */
data class NormRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {

    fun sanitized(): NormRect {
        val l = min(left, right).coerceIn(0f, 1f)
        val r = max(left, right).coerceIn(0f, 1f)
        val t = min(top, bottom).coerceIn(0f, 1f)
        val b = max(top, bottom).coerceIn(0f, 1f)
        if (r - l < MIN_SIZE || b - t < MIN_SIZE) return DEFAULT
        return if (l == left && r == right && t == top && b == bottom) this else NormRect(l, t, r, b)
    }

    companion object {
        const val MIN_SIZE = 0.02f
        val DEFAULT = NormRect(0.06f, 0.36f, 0.94f, 0.60f)
    }
}

/**
 * Toate setările filtrului. Banda din modul Cortină și zona desenată sunt
 * exprimate în fracțiuni din ecran, astfel încât să rămână corecte după rotire.
 */
data class OverlaySettings(
    val mode: ProtectionMode = ProtectionMode.PATTERN,
    val pattern: PatternType = PatternType.VERTICAL_STRIPES,
    /** Opacitatea cerută de utilizator, 0f..0.9f. */
    val opacity: Float = 0.45f,
    val lineThicknessDp: Float = 2f,
    val lineSpacingDp: Float = 3f,
    /** Centrul benzii vizibile, ca fracțiune din înălțimea ecranului. */
    val bandCenter: Float = 0.5f,
    /** Înălțimea benzii vizibile, ca fracțiune din înălțimea ecranului. */
    val bandHeight: Float = 0.25f,
    val showBandHandle: Boolean = true,
    /** Zona care rămâne vizibilă în modul „Zonă desenată”. */
    val zoneShape: ZoneShape = ZoneShape.RECTANGLE,
    val zoneRect: NormRect = NormRect.DEFAULT,
    val zonePath: List<NormPoint> = emptyList(),
    val showZoneButton: Boolean = true,
) {

    val bandTop: Float get() = bandCenter - bandHeight / 2f
    val bandBottom: Float get() = bandCenter + bandHeight / 2f

    /**
     * Poziția benzii pe un domeniu fix 0..1 (0 = lipită sus, 1 = lipită jos),
     * independent de înălțimea ei. Folosită de glisorul din aplicație.
     */
    val bandPosition: Float
        get() {
            val free = 1f - bandHeight
            return if (free <= 0f) 0f else ((bandCenter - bandHeight / 2f) / free).coerceIn(0f, 1f)
        }

    fun withBandPosition(position: Float): OverlaySettings {
        val p = position.coerceIn(0f, 1f)
        return copy(bandCenter = bandHeight / 2f + p * (1f - bandHeight))
    }

    /** Readuce toate valorile în domeniile permise. */
    fun sanitized(): OverlaySettings {
        val height = bandHeight.coerceIn(MIN_BAND_HEIGHT, MAX_BAND_HEIGHT)
        return copy(
            opacity = opacity.coerceIn(0f, MAX_OPACITY),
            lineThicknessDp = lineThicknessDp.coerceIn(MIN_THICKNESS_DP, MAX_THICKNESS_DP),
            lineSpacingDp = lineSpacingDp.coerceIn(MIN_SPACING_DP, MAX_SPACING_DP),
            bandHeight = height,
            bandCenter = bandCenter.coerceIn(height / 2f, 1f - height / 2f),
            zoneRect = zoneRect.sanitized(),
            zoneShape = if (zoneShape == ZoneShape.FREEHAND && zonePath.size < MIN_PATH_POINTS) {
                ZoneShape.RECTANGLE
            } else {
                zoneShape
            },
        )
    }

    companion object {
        const val MAX_OPACITY = 0.9f
        const val MIN_THICKNESS_DP = 1f
        const val MAX_THICKNESS_DP = 12f
        const val MIN_SPACING_DP = 1f
        const val MAX_SPACING_DP = 24f
        const val MIN_BAND_HEIGHT = 0.08f
        const val MAX_BAND_HEIGHT = 0.8f
        const val MIN_PATH_POINTS = 3
        const val MAX_PATH_POINTS = 400
    }
}
