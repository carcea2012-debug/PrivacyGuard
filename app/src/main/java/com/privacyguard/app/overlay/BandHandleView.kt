package com.privacyguard.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.privacyguard.app.R

/**
 * Mâner mic, tactil, afișat la marginea dreaptă a benzii în modul Cortină.
 *  - zona de sus: trage ca să muți marginea de sus a benzii (redimensionare);
 *  - zona de jos: trage ca să muți marginea de jos (redimensionare);
 *  - mijlocul: trage ca să muți toată banda.
 *
 * Este într-o fereastră separată de filtru, pentru că filtrul trebuie să rămână
 * FLAG_NOT_TOUCHABLE. Mânerul ocupă doar o fâșie îngustă, deci restul ecranului
 * rămâne complet utilizabil.
 */
class BandHandleView(
    context: Context,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        fun onHandleDrag(zone: Zone, deltaPx: Float)
        fun onHandleRelease()
    }

    enum class Zone { MOVE, RESIZE_TOP, RESIZE_BOTTOM }

    private val density = resources.displayMetrics.density
    private val edgeZonePx = EDGE_ZONE_DP * density

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xD9263238.toInt()
        style = Paint.Style.FILL
    }
    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x9933B5E5.toInt()
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFECEFF1.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val rect = RectF()
    private val zoneRect = RectF()
    private var activeZone: Zone? = null
    private var lastRawY = 0f

    init {
        contentDescription = context.getString(R.string.handle_cd)
        isClickable = true
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val radius = w / 2f
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, backgroundPaint)

        when (activeZone) {
            Zone.RESIZE_TOP -> {
                zoneRect.set(0f, 0f, w, edgeZonePx)
                canvas.drawRoundRect(zoneRect, radius, radius, activePaint)
            }
            Zone.RESIZE_BOTTOM -> {
                zoneRect.set(0f, h - edgeZonePx, w, h)
                canvas.drawRoundRect(zoneRect, radius, radius, activePaint)
            }
            Zone.MOVE -> canvas.drawRoundRect(rect, radius, radius, activePaint)
            null -> Unit
        }

        val cx = w / 2f
        val arm = w * 0.22f
        val tip = 3f * density

        // Săgeată în sus (redimensionare din marginea de sus)
        val topY = edgeZonePx / 2f
        canvas.drawLine(cx - arm, topY + tip, cx, topY - tip, linePaint)
        canvas.drawLine(cx, topY - tip, cx + arm, topY + tip, linePaint)

        // Săgeată în jos (redimensionare din marginea de jos)
        val bottomY = h - edgeZonePx / 2f
        canvas.drawLine(cx - arm, bottomY - tip, cx, bottomY + tip, linePaint)
        canvas.drawLine(cx, bottomY + tip, cx + arm, bottomY - tip, linePaint)

        // Trei linii de prindere la mijloc (mutare)
        val cy = h / 2f
        val gap = 5f * density
        for (i in -1..1) {
            val y = cy + i * gap
            canvas.drawLine(cx - arm, y, cx + arm, y, linePaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activeZone = zoneFor(event.y)
                // rawY: fereastra se mută sub deget în timpul tragerii,
                // deci coordonatele locale nu sunt stabile.
                lastRawY = event.rawY
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val zone = activeZone ?: return false
                val dy = event.rawY - lastRawY
                if (dy != 0f) {
                    lastRawY = event.rawY
                    listener.onHandleDrag(zone, dy)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (activeZone != null) {
                    activeZone = null
                    invalidate()
                    listener.onHandleRelease()
                    performClick()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (activeZone != null) {
                    activeZone = null
                    invalidate()
                    listener.onHandleRelease()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun zoneFor(y: Float): Zone = when {
        y < edgeZonePx -> Zone.RESIZE_TOP
        y > height - edgeZonePx -> Zone.RESIZE_BOTTOM
        else -> Zone.MOVE
    }

    companion object {
        const val WIDTH_DP = 28f
        const val EDGE_ZONE_DP = 24f
        const val MIN_HEIGHT_DP = 76f
        const val MARGIN_END_DP = 6f
    }
}
