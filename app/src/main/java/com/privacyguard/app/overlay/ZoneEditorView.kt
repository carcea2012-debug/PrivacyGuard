package com.privacyguard.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import com.privacyguard.app.data.NormPoint
import com.privacyguard.app.data.NormRect
import com.privacyguard.app.data.OverlaySettings
import com.privacyguard.app.data.ZoneShape
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Suprafața pe care utilizatorul desenează cu degetul zona care rămâne vizibilă.
 *  - Dreptunghi: tragi în diagonală, de la un colț la celălalt.
 *  - Contur liber: încercuiești zona; conturul se închide automat la ridicarea degetului.
 *
 * Fiecare desen nou îl înlocuiește pe cel anterior. Restul ecranului este
 * întunecat parțial, ca utilizatorul să vadă ce se află dedesubt.
 */
class ZoneEditorView(
    context: Context,
    initial: OverlaySettings,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        fun onDrawingStarted(y: Float, viewHeight: Int)
    }

    data class Result(val shape: ZoneShape, val rect: NormRect, val points: List<NormPoint>)

    private val density = resources.displayMetrics.density
    private val minSizePx = 32f * density
    private val minSpacingPx = 4f * density
    private val cornerRadiusPx = ZoneGeometry.CORNER_RADIUS_DP * density

    /** Forma folosită pentru următorul desen. */
    var drawShape: ZoneShape = initial.zoneShape

    private var resultShape = initial.zoneShape
    private var resultRect = initial.zoneRect
    private var resultPoints = initial.zonePath
    private var changed = false

    private var dragging = false
    private var startX = 0f
    private var startY = 0f
    private var currentX = 0f
    private var currentY = 0f
    private val livePoints = ArrayList<PointF>()

    private val path = Path()

    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x9E000000.toInt()
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val liveBorderPaint = Paint(borderPaint).apply {
        pathEffect = DashPathEffect(floatArrayOf(10f * density, 7f * density), 0f)
    }

    /** Zona nouă, sau null dacă utilizatorul nu a desenat nimic valid. */
    fun result(): Result? = if (changed) Result(resultShape, resultRect, resultPoints) else null

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (dragging) {
            buildLivePath()
        } else {
            ZoneGeometry.buildPath(path, resultShape, resultRect, resultPoints, w, h, cornerRadiusPx)
        }

        path.fillType = Path.FillType.INVERSE_WINDING
        canvas.drawPath(path, dimPaint)
        path.fillType = Path.FillType.WINDING
        canvas.drawPath(path, if (dragging) liveBorderPaint else borderPaint)
    }

    private fun buildLivePath() {
        path.reset()
        when (drawShape) {
            ZoneShape.RECTANGLE -> path.addRoundRect(
                min(startX, currentX),
                min(startY, currentY),
                max(startX, currentX),
                max(startY, currentY),
                cornerRadiusPx,
                cornerRadiusPx,
                Path.Direction.CW,
            )

            ZoneShape.FREEHAND -> {
                if (livePoints.isEmpty()) return
                path.moveTo(livePoints[0].x, livePoints[0].y)
                for (i in 1 until livePoints.size) {
                    path.lineTo(livePoints[i].x, livePoints[i].y)
                }
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x.coerceIn(0f, width.toFloat())
        val y = event.y.coerceIn(0f, height.toFloat())

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                startX = x
                startY = y
                currentX = x
                currentY = y
                livePoints.clear()
                livePoints.add(PointF(x, y))
                listener.onDrawingStarted(y, height)
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!dragging) return false
                if (drawShape == ZoneShape.FREEHAND) {
                    for (i in 0 until event.historySize) {
                        addLivePoint(event.getHistoricalX(i), event.getHistoricalY(i))
                    }
                    addLivePoint(event.x, event.y)
                }
                currentX = x
                currentY = y
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    currentX = x
                    currentY = y
                    if (drawShape == ZoneShape.FREEHAND) addLivePoint(event.x, event.y)
                    commit()
                    dragging = false
                    invalidate()
                    performClick()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                livePoints.clear()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun addLivePoint(rawX: Float, rawY: Float) {
        val x = rawX.coerceIn(0f, width.toFloat())
        val y = rawY.coerceIn(0f, height.toFloat())
        val last = livePoints.lastOrNull()
        if (last == null || hypot(x - last.x, y - last.y) >= minSpacingPx) {
            livePoints.add(PointF(x, y))
        }
    }

    private fun commit() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        when (drawShape) {
            ZoneShape.RECTANGLE -> {
                val l = min(startX, currentX)
                val r = max(startX, currentX)
                val t = min(startY, currentY)
                val b = max(startY, currentY)
                if (r - l >= minSizePx && b - t >= minSizePx) {
                    resultShape = ZoneShape.RECTANGLE
                    resultRect = NormRect(l / w, t / h, r / w, b / h)
                    changed = true
                }
            }

            ZoneShape.FREEHAND -> {
                if (livePoints.size >= OverlaySettings.MIN_PATH_POINTS) {
                    var minX = Float.MAX_VALUE
                    var maxX = -Float.MAX_VALUE
                    var minY = Float.MAX_VALUE
                    var maxY = -Float.MAX_VALUE
                    for (p in livePoints) {
                        minX = min(minX, p.x)
                        maxX = max(maxX, p.x)
                        minY = min(minY, p.y)
                        maxY = max(maxY, p.y)
                    }
                    if (maxX - minX >= minSizePx && maxY - minY >= minSizePx) {
                        resultShape = ZoneShape.FREEHAND
                        resultPoints = downsample(livePoints, OverlaySettings.MAX_PATH_POINTS)
                            .map { NormPoint(it.x / w, it.y / h) }
                        changed = true
                    }
                }
            }
        }
        livePoints.clear()
    }

    private fun downsample(source: List<PointF>, maxPoints: Int): List<PointF> {
        if (source.size <= maxPoints) return source
        val step = source.size.toFloat() / maxPoints
        return List(maxPoints) { i -> source[(i * step).toInt().coerceAtMost(source.size - 1)] }
    }

    companion object {
        const val ACCENT = 0xFF4FC3F7.toInt()
    }
}
