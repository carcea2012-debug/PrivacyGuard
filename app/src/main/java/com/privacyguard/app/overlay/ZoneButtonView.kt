package com.privacyguard.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import com.privacyguard.app.R
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Butonul rotund cu creion afișat în modul „Zonă desenată”.
 * Atingere scurtă: deschide editorul. Tragere în sus / jos: mută butonul.
 */
class ZoneButtonView(
    context: Context,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        fun onZoneButtonClick()
        fun onZoneButtonDrag(deltaY: Float)
    }

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xE0263238.toInt()
        style = Paint.Style.FILL
    }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x664FC3F7
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ZoneEditorView.ACCENT
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val icon = ContextCompat.getDrawable(context, R.drawable.ic_edit)?.mutate()

    private var downRawY = 0f
    private var lastRawY = 0f
    private var dragging = false

    init {
        contentDescription = context.getString(R.string.zone_button_cd)
        isClickable = true
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - ringPaint.strokeWidth
        if (radius <= 0f) return
        canvas.drawCircle(cx, cy, radius, backgroundPaint)
        if (isPressed) canvas.drawCircle(cx, cy, radius, pressedPaint)
        canvas.drawCircle(cx, cy, radius, ringPaint)

        icon?.let {
            val half = (11f * density).roundToInt()
            it.setBounds(cx.roundToInt() - half, cy.roundToInt() - half, cx.roundToInt() + half, cy.roundToInt() + half)
            it.draw(canvas)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawY = event.rawY
                lastRawY = event.rawY
                dragging = false
                isPressed = true
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(event.rawY - downRawY) > touchSlop) {
                    dragging = true
                    isPressed = false
                    invalidate()
                }
                if (dragging) {
                    listener.onZoneButtonDrag(event.rawY - lastRawY)
                    lastRawY = event.rawY
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val wasDragging = dragging
                dragging = false
                isPressed = false
                invalidate()
                if (!wasDragging) performClick()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                isPressed = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        listener.onZoneButtonClick()
        return true
    }
}
