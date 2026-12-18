package com.privacyguard.app.overlay

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.privacyguard.app.R
import com.privacyguard.app.data.OverlaySettings
import com.privacyguard.app.data.ZoneShape
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Fereastra de editare afișată peste orice aplicație: suprafața de desen plus o
 * bară cu alegerea formei și butoanele „Anulează” / „Gata”.
 *
 * Bara se mută automat în jumătatea opusă celei în care desenează utilizatorul,
 * ca să nu acopere zona. Butonul Înapoi anulează editarea.
 */
class ZoneEditorOverlay(
    private val context: Context,
    initial: OverlaySettings,
    private val callbacks: Callbacks,
) {

    interface Callbacks {
        fun onEditorDone(result: ZoneEditorView.Result?)
        fun onEditorCancel()
    }

    private enum class PillStyle { NORMAL, SELECTED, PRIMARY }

    private val density = context.resources.displayMetrics.density
    private var insetTop = 0
    private var insetBottom = 0
    private var toolbarAtTop = true

    private val editorView = ZoneEditorView(
        context,
        initial,
        object : ZoneEditorView.Listener {
            override fun onDrawingStarted(y: Float, viewHeight: Int) {
                val wantTop = y > viewHeight / 2f
                if (wantTop != toolbarAtTop) {
                    toolbarAtTop = wantTop
                    applyToolbarPosition()
                }
            }
        },
    )

    private val hintView = TextView(context).apply {
        setTextColor(Color.WHITE)
        textSize = 14f
        setLineSpacing(0f, 1.15f)
    }

    private val rectButton = createPill(context.getString(R.string.zone_shape_rect)) {
        selectShape(ZoneShape.RECTANGLE)
    }
    private val freeButton = createPill(context.getString(R.string.zone_shape_free)) {
        selectShape(ZoneShape.FREEHAND)
    }
    private val cancelButton = createPill(context.getString(R.string.editor_cancel)) {
        callbacks.onEditorCancel()
    }
    private val doneButton = createPill(context.getString(R.string.editor_done)) {
        callbacks.onEditorDone(editorView.result())
    }

    private val toolbar = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(0xEB1E2125.toInt())
        }
        val pad = dp(14)
        setPadding(pad, pad, pad, pad)
        // Atingerile pe fundalul barei nu trebuie să ajungă la suprafața de desen.
        isClickable = true
    }

    /** Rădăcina ferestrei; se adaugă prin WindowManager. */
    val root: FrameLayout = object : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                    callbacks.onEditorCancel()
                }
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    init {
        toolbar.addView(
            hintView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        toolbar.addView(row(rectButton, freeButton), rowParams(dp(12)))
        toolbar.addView(row(cancelButton, doneButton), rowParams(dp(8)))
        stylePill(cancelButton, PillStyle.NORMAL)
        stylePill(doneButton, PillStyle.PRIMARY)

        root.addView(
            editorView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        root.addView(
            toolbar,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        root.isFocusableInTouchMode = true

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            insetTop = bars.top
            insetBottom = bars.bottom
            applyToolbarPosition()
            insets
        }

        selectShape(initial.zoneShape)
        applyToolbarPosition()
        root.post { root.requestFocus() }
    }

    private fun selectShape(shape: ZoneShape) {
        editorView.drawShape = shape
        hintView.setText(
            if (shape == ZoneShape.RECTANGLE) R.string.editor_hint_rect else R.string.editor_hint_free
        )
        stylePill(rectButton, if (shape == ZoneShape.RECTANGLE) PillStyle.SELECTED else PillStyle.NORMAL)
        stylePill(freeButton, if (shape == ZoneShape.FREEHAND) PillStyle.SELECTED else PillStyle.NORMAL)
    }

    private fun applyToolbarPosition() {
        val lp = toolbar.layoutParams as? FrameLayout.LayoutParams ?: return
        val margin = dp(12)
        lp.gravity = if (toolbarAtTop) Gravity.TOP else Gravity.BOTTOM
        lp.setMargins(
            margin,
            if (toolbarAtTop) max(insetTop, dp(24)) + margin else margin,
            margin,
            if (toolbarAtTop) margin else max(insetBottom, dp(16)) + margin,
        )
        toolbar.layoutParams = lp
    }

    private fun createPill(text: String, onClick: () -> Unit): TextView = TextView(context).apply {
        this.text = text
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun stylePill(view: TextView, style: PillStyle) {
        val radius = dp(22).toFloat()
        val content = GradientDrawable().apply {
            cornerRadius = radius
            when (style) {
                PillStyle.PRIMARY -> setColor(ZoneEditorView.ACCENT)
                PillStyle.SELECTED -> {
                    setColor(0x334FC3F7)
                    setStroke(dp(2), ZoneEditorView.ACCENT)
                }
                PillStyle.NORMAL -> setColor(0x26FFFFFF)
            }
        }
        val mask = GradientDrawable().apply {
            cornerRadius = radius
            setColor(Color.WHITE)
        }
        view.background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), content, mask)
        view.setTextColor(if (style == PillStyle.PRIMARY) 0xFF00344F.toInt() else Color.WHITE)
    }

    private fun row(first: View, second: View): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(
            first,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) },
        )
        addView(
            second,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) },
        )
    }

    private fun rowParams(topMargin: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { this.topMargin = topMargin }

    private fun dp(value: Int): Int = (value * density).roundToInt()
}
