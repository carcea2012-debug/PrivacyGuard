package com.privacyguard.app.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import com.privacyguard.app.data.NormPoint
import com.privacyguard.app.data.NormRect
import com.privacyguard.app.data.OverlaySettings
import com.privacyguard.app.data.PatternType
import com.privacyguard.app.data.ProtectionMode
import com.privacyguard.app.data.ZoneShape
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Stratul desenat peste ecran.
 *
 * Consum minim de baterie:
 *  - nu există animații sau bucle de redesenare; invalidate() se cheamă doar când
 *    se schimbă o setare care afectează desenul;
 *  - modelele (dungi, grilă, puncte) sunt o mică „dală” bitmap repetată printr-un
 *    BitmapShader, deci tot ecranul se desenează cu un singur apel drawPaint();
 *  - opacitatea nu se aplică aici, ci pe fereastră (LayoutParams.alpha), unde o
 *    compune sistemul fără a redesena View-ul.
 *
 * Conținutul se desenează cu negru opac; transparența vine din fereastră
 * (în serviciu) sau din View.alpha (în previzualizarea din aplicație).
 */
class PrivacyOverlayView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density

    private var settings: OverlaySettings? = null

    private val solidPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private val shaderPaint = Paint().apply {
        style = Paint.Style.FILL
        isFilterBitmap = false
    }

    private var shaderKey: ShaderKey? = null

    private val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }
    private val zonePath = Path()
    private var zoneKey: ZoneKey? = null
    private val zoneCornerRadiusPx = ZoneGeometry.CORNER_RADIUS_DP * density

    /** Apelat când View-ul își schimbă dimensiunea (prima afișare, rotire). */
    var onSizeChangedListener: ((width: Int, height: Int) -> Unit)? = null

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
        isFocusable = false
    }

    fun setSettings(newSettings: OverlaySettings) {
        val old = settings
        settings = newSettings
        if (old == null || needsRedraw(old, newSettings)) {
            invalidate()
        }
    }

    private fun needsRedraw(old: OverlaySettings, new: OverlaySettings): Boolean {
        if (old.mode != new.mode) return true
        return when (new.mode) {
            ProtectionMode.PATTERN ->
                old.pattern != new.pattern ||
                    dpToPx(old.lineThicknessDp) != dpToPx(new.lineThicknessDp) ||
                    dpToPx(old.lineSpacingDp) != dpToPx(new.lineSpacingDp)

            ProtectionMode.CURTAIN ->
                old.bandCenter != new.bandCenter || old.bandHeight != new.bandHeight

            ProtectionMode.SPOTLIGHT ->
                old.zoneShape != new.zoneShape ||
                    old.zoneRect != new.zoneRect ||
                    old.zonePath != new.zonePath

            ProtectionMode.DIM -> false
        }
    }

    // Toate operațiile de desen sunt disjuncte, deci alpha poate fi aplicat
    // direct, fără un strat intermediar (offscreen buffer).
    override fun hasOverlappingRendering(): Boolean = false

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        onSizeChangedListener?.invoke(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val s = settings ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        when (s.mode) {
            ProtectionMode.PATTERN -> {
                ensureShader(s)
                canvas.drawPaint(shaderPaint)
            }

            ProtectionMode.CURTAIN -> {
                val top = (s.bandTop * h).coerceIn(0f, h)
                val bottom = (s.bandBottom * h).coerceIn(top, h)
                if (top > 0f) canvas.drawRect(0f, 0f, w, top, solidPaint)
                if (bottom < h) canvas.drawRect(0f, bottom, w, h, solidPaint)
            }

            ProtectionMode.SPOTLIGHT -> {
                // Calea are umplere inversă: se colorează tot ce este în afara zonei.
                ensureZonePath(s)
                canvas.drawPath(zonePath, zonePaint)
            }

            ProtectionMode.DIM -> canvas.drawColor(Color.BLACK)
        }
    }

    private fun ensureZonePath(s: OverlaySettings) {
        val key = ZoneKey(s.zoneShape, s.zoneRect, s.zonePath, width, height)
        if (key == zoneKey) return
        ZoneGeometry.buildPath(
            zonePath,
            s.zoneShape,
            s.zoneRect,
            s.zonePath,
            width.toFloat(),
            height.toFloat(),
            zoneCornerRadiusPx,
        )
        zonePath.fillType = Path.FillType.INVERSE_WINDING
        zoneKey = key
    }

    private fun ensureShader(s: OverlaySettings) {
        val thickness = dpToPx(s.lineThicknessDp)
        val spacing = dpToPx(s.lineSpacingDp)
        val key = ShaderKey(s.pattern, thickness, spacing)
        if (key == shaderKey && shaderPaint.shader != null) return

        val tile = createTile(s.pattern, thickness, spacing)
        shaderPaint.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        shaderKey = key
    }

    private fun createTile(pattern: PatternType, thickness: Int, spacing: Int): Bitmap {
        val period = thickness + spacing
        return when (pattern) {
            PatternType.VERTICAL_STRIPES -> {
                val bmp = Bitmap.createBitmap(period, 1, Bitmap.Config.ARGB_8888)
                Canvas(bmp).drawRect(0f, 0f, thickness.toFloat(), 1f, solidPaint)
                bmp
            }

            PatternType.HORIZONTAL_STRIPES -> {
                val bmp = Bitmap.createBitmap(1, period, Bitmap.Config.ARGB_8888)
                Canvas(bmp).drawRect(0f, 0f, 1f, thickness.toFloat(), solidPaint)
                bmp
            }

            PatternType.GRID -> {
                val bmp = Bitmap.createBitmap(period, period, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.drawRect(0f, 0f, thickness.toFloat(), period.toFloat(), solidPaint)
                c.drawRect(0f, 0f, period.toFloat(), thickness.toFloat(), solidPaint)
                bmp
            }

            PatternType.DOTS -> {
                // Plasă de puncte decalate pe rânduri alternative (aspect de „mesh”).
                // Punctele de la marginile dalei se completează la repetare.
                val bmp = Bitmap.createBitmap(period, period * 2, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
                val radius = max(thickness / 2f, 0.75f)
                val p = period.toFloat()
                c.drawCircle(p / 2f, p / 2f, radius, dotPaint)
                c.drawCircle(0f, p * 1.5f, radius, dotPaint)
                c.drawCircle(p, p * 1.5f, radius, dotPaint)
                bmp
            }
        }
    }

    private fun dpToPx(dp: Float): Int = max(1, (dp * density).roundToInt())

    private data class ShaderKey(val pattern: PatternType, val thicknessPx: Int, val spacingPx: Int)

    private data class ZoneKey(
        val shape: ZoneShape,
        val rect: NormRect,
        val points: List<NormPoint>,
        val width: Int,
        val height: Int,
    )
}
