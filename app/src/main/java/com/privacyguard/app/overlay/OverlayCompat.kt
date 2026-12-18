package com.privacyguard.app.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import com.privacyguard.app.data.OverlaySettings

/** Utilitare pentru ferestrele overlay, cu diferențele între versiunile Android. */
object OverlayCompat {

    /**
     * Marjă sub limita sistemului: opacitatea combinată este calculată în virgulă
     * mobilă, iar o valoare egală la limită poate fi rotunjită peste ea.
     */
    private const val SAFETY_MARGIN = 0.01f

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    /**
     * Opacitatea maximă a unei ferestre overlay prin care atingerile încă trec.
     *
     * Începând cu Android 12, sistemul blochează atingerile care trec printr-o
     * fereastră TYPE_APPLICATION_OVERLAY cu FLAG_NOT_TOUCHABLE dacă opacitatea ei
     * (LayoutParams.alpha) depășește InputManager.getMaximumObscuringOpacityForTouch()
     * (implicit 0.8). De aceea opacitatea se aplică pe fereastră, nu pe conținut,
     * și se limitează la această valoare.
     */
    fun maxPassThroughOpacity(context: Context): Float {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return OverlaySettings.MAX_OPACITY
        val inputManager = context.getSystemService(InputManager::class.java)
        val systemMax = inputManager?.maximumObscuringOpacityForTouch ?: 0.8f
        return (systemMax - SAFETY_MARGIN).coerceIn(0f, OverlaySettings.MAX_OPACITY)
    }

    fun effectiveOpacity(requested: Float, maxPassThrough: Float): Float =
        requested.coerceIn(0f, maxPassThrough)

    /**
     * Parametrii unei ferestre overlay. Fereastra filtrului este netactilă
     * (atingerile trec prin ea); fereastra mânerului benzii este tactilă.
     */
    fun createLayoutParams(
        width: Int,
        height: Int,
        touchable: Boolean,
        focusable: Boolean = false,
        title: String = if (touchable) "PrivacyGuard control" else "PrivacyGuard overlay",
    ): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!focusable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (!touchable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                // Fără inset-uri: fereastra acoperă și zona barelor de sistem.
                fitInsetsTypes = 0
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            this.title = title
        }
    }
}
