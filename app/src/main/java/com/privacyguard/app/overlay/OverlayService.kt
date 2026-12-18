package com.privacyguard.app.overlay

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.privacyguard.app.data.OverlaySettings
import com.privacyguard.app.data.ProtectionMode
import com.privacyguard.app.data.SettingsRepository
import com.privacyguard.app.tile.PrivacyTileService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Serviciu în prim-plan care ține filtrul afișat peste toate aplicațiile.
 *
 * Nu are bucle sau timere: reacționează doar la schimbările de setări (StateFlow)
 * și redesenează View-ul doar când e nevoie.
 */
class OverlayService :
    LifecycleService(),
    BandHandleView.Listener,
    ZoneButtonView.Listener,
    ZoneEditorOverlay.Callbacks {

    companion object {
        private const val TAG = "PrivacyGuard"

        const val ACTION_START = "com.privacyguard.app.action.START"
        const val ACTION_STOP = "com.privacyguard.app.action.STOP"
        const val ACTION_EDIT_ZONE = "com.privacyguard.app.action.EDIT_ZONE"

        private const val ZONE_BUTTON_SIZE_DP = 46f
        private const val ZONE_BUTTON_MARGIN_DP = 12f
        private const val ZONE_BUTTON_DEFAULT_OFFSET_DP = 160f

        private val running = MutableStateFlow(false)

        /** true cât timp filtrul este afișat pe ecran. */
        val isRunning: StateFlow<Boolean> = running.asStateFlow()

        /**
         * Pornește filtrul. Întoarce false dacă lipsește permisiunea de overlay
         * sau dacă sistemul nu permite pornirea serviciului din contextul curent.
         */
        fun start(context: Context): Boolean = send(context, ACTION_START)

        /**
         * Pornește filtrul (dacă nu rulează) în modul „Zonă desenată” și deschide
         * editorul de zonă peste aplicația afișată.
         */
        fun editZone(context: Context): Boolean = send(context, ACTION_EDIT_ZONE)

        private fun send(context: Context, action: String): Boolean {
            if (!OverlayCompat.canDrawOverlays(context)) return false
            val intent = Intent(context, OverlayService::class.java).setAction(action)
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: IllegalStateException) {
                // Include ForegroundServiceStartNotAllowedException (Android 12+).
                Log.w(TAG, "Pornirea serviciului a fost refuzată de sistem", e)
                false
            } catch (e: SecurityException) {
                Log.w(TAG, "Pornirea serviciului a fost refuzată de sistem", e)
                false
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }

    private lateinit var windowManager: WindowManager

    private var overlayView: PrivacyOverlayView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    private var handleView: BandHandleView? = null
    private var handleParams: WindowManager.LayoutParams? = null

    private var zoneButton: ZoneButtonView? = null
    private var zoneButtonParams: WindowManager.LayoutParams? = null
    /** Distanța butonului creion față de marginea de jos a ecranului, în px. */
    private var zoneButtonOffset = -1f

    private var editor: ZoneEditorOverlay? = null

    private var settingsJob: Job? = null
    private var lastNotifiedMode: ProtectionMode? = null
    private var maxPassThroughOpacity = OverlaySettings.MAX_OPACITY

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        maxPassThroughOpacity = OverlayCompat.maxPassThroughOpacity(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        // startForeground trebuie apelat imediat după startForegroundService(),
        // înaintea oricărei alte verificări, altfel sistemul închide aplicația.
        if (!promoteToForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!OverlayCompat.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (overlayView == null) {
            if (!attachOverlay()) {
                stopSelf()
                return START_NOT_STICKY
            }
            observeSettings()
        }

        if (intent?.action == ACTION_EDIT_ZONE) {
            startZoneEditing()
        }

        // Dacă sistemul oprește procesul, serviciul este repornit și filtrul revine.
        return START_STICKY
    }

    private fun promoteToForeground(): Boolean {
        val mode = SettingsRepository.current.mode
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        return try {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.NOTIFICATION_ID,
                NotificationHelper.build(this, mode),
                type,
            )
            lastNotifiedMode = mode
            true
        } catch (e: IllegalStateException) {
            Log.w(TAG, "startForeground refuzat", e)
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "startForeground refuzat", e)
            false
        }
    }

    private fun attachOverlay(): Boolean {
        val view = PrivacyOverlayView(this)
        val params = OverlayCompat.createLayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            touchable = false,
        )
        val initial = SettingsRepository.current
        view.setSettings(initial)
        params.alpha = OverlayCompat.effectiveOpacity(initial.opacity, maxPassThroughOpacity)
        view.onSizeChangedListener = { _, _ -> updateHandle(SettingsRepository.current) }

        return try {
            windowManager.addView(view, params)
            overlayView = view
            overlayParams = params
            running.value = true
            PrivacyTileService.requestUpdate(this)
            true
        } catch (e: RuntimeException) {
            // BadTokenException / SecurityException: permisiunea a fost retrasă.
            Log.w(TAG, "Nu pot adăuga overlay-ul", e)
            false
        }
    }

    private fun observeSettings() {
        settingsJob?.cancel()
        settingsJob = lifecycleScope.launch {
            SettingsRepository.settings.collect { applySettings(it) }
        }
    }

    private fun applySettings(s: OverlaySettings) {
        val view = overlayView ?: return
        val params = overlayParams ?: return

        view.setSettings(s)

        val alpha = OverlayCompat.effectiveOpacity(s.opacity, maxPassThroughOpacity)
        if (params.alpha != alpha) {
            params.alpha = alpha
            safeUpdateLayout(view, params)
        }

        updateHandle(s)
        updateZoneButton(s)

        if (s.mode != lastNotifiedMode) {
            lastNotifiedMode = s.mode
            NotificationHelper.update(this, s.mode)
            PrivacyTileService.requestUpdate(this)
        }
    }

    // ---------- Mânerul benzii (modul Cortină) ----------

    private fun updateHandle(s: OverlaySettings) {
        val screenHeight = overlayView?.height ?: 0
        val shouldShow = s.mode == ProtectionMode.CURTAIN && s.showBandHandle && screenHeight > 0
        if (!shouldShow) {
            removeHandle()
            return
        }

        val density = resources.displayMetrics.density
        val minHeight = (BandHandleView.MIN_HEIGHT_DP * density).roundToInt()
        val top = (s.bandTop * screenHeight).roundToInt()
        val bottom = (s.bandBottom * screenHeight).roundToInt()
        val handleHeight = max(bottom - top, minHeight).coerceAtMost(screenHeight)
        val centerY = (top + bottom) / 2
        val y = (centerY - handleHeight / 2).coerceIn(0, screenHeight - handleHeight)

        val existing = handleView
        val params = handleParams
        if (existing == null || params == null) {
            addHandle(y, handleHeight, density)
        } else if (params.y != y || params.height != handleHeight) {
            params.y = y
            params.height = handleHeight
            safeUpdateLayout(existing, params)
        }
    }

    private fun addHandle(y: Int, height: Int, density: Float) {
        val view = BandHandleView(this, this)
        val params = OverlayCompat.createLayoutParams(
            (BandHandleView.WIDTH_DP * density).roundToInt(),
            height,
            touchable = true,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (BandHandleView.MARGIN_END_DP * density).roundToInt()
            this.y = y
        }
        try {
            windowManager.addView(view, params)
            handleView = view
            handleParams = params
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nu pot adăuga mânerul benzii", e)
        }
    }

    private fun removeHandle() {
        val view = handleView ?: return
        runCatching { windowManager.removeView(view) }
        handleView = null
        handleParams = null
    }

    override fun onHandleDrag(zone: BandHandleView.Zone, deltaPx: Float) {
        val screenHeight = overlayView?.height?.takeIf { it > 0 } ?: return
        val d = deltaPx / screenHeight
        val minH = OverlaySettings.MIN_BAND_HEIGHT
        val maxH = OverlaySettings.MAX_BAND_HEIGHT

        // persist = false: în timpul tragerii se actualizează doar memoria.
        SettingsRepository.update(persist = false) { s ->
            val top = s.bandTop
            val bottom = s.bandBottom
            when (zone) {
                BandHandleView.Zone.MOVE -> s.copy(bandCenter = s.bandCenter + d)

                // coerceAtMost/coerceAtLeast în lanț (nu coerceIn), ca erorile de
                // rotunjire în virgulă mobilă să nu poată produce un interval invalid.
                BandHandleView.Zone.RESIZE_TOP -> {
                    val newTop = (top + d)
                        .coerceAtMost(bottom - minH)
                        .coerceAtLeast(max(0f, bottom - maxH))
                    s.copy(bandCenter = (newTop + bottom) / 2f, bandHeight = bottom - newTop)
                }

                BandHandleView.Zone.RESIZE_BOTTOM -> {
                    val newBottom = (bottom + d)
                        .coerceAtLeast(top + minH)
                        .coerceAtMost(minOf(1f, top + maxH))
                    s.copy(bandCenter = (top + newBottom) / 2f, bandHeight = newBottom - top)
                }
            }
        }
    }

    override fun onHandleRelease() {
        SettingsRepository.persist()
    }

    // ---------- Zona desenată: buton creion și editor ----------

    private fun updateZoneButton(s: OverlaySettings) {
        val shouldShow = s.mode == ProtectionMode.SPOTLIGHT &&
            s.showZoneButton &&
            editor == null &&
            overlayView != null
        if (!shouldShow) {
            removeZoneButton()
            return
        }
        if (zoneButton != null) return

        val density = resources.displayMetrics.density
        val size = (ZONE_BUTTON_SIZE_DP * density).roundToInt()
        if (zoneButtonOffset < 0f) zoneButtonOffset = ZONE_BUTTON_DEFAULT_OFFSET_DP * density

        val view = ZoneButtonView(this, this)
        val params = OverlayCompat.createLayoutParams(size, size, touchable = true).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = (ZONE_BUTTON_MARGIN_DP * density).roundToInt()
            y = zoneButtonOffset.roundToInt()
        }
        try {
            windowManager.addView(view, params)
            zoneButton = view
            zoneButtonParams = params
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nu pot adăuga butonul creion", e)
        }
    }

    private fun removeZoneButton() {
        val view = zoneButton ?: return
        runCatching { windowManager.removeView(view) }
        zoneButton = null
        zoneButtonParams = null
    }

    override fun onZoneButtonClick() {
        startZoneEditing()
    }

    override fun onZoneButtonDrag(deltaY: Float) {
        val view = zoneButton ?: return
        val params = zoneButtonParams ?: return
        val screenHeight = overlayView?.height?.takeIf { it > 0 } ?: return
        // Gravitatea este BOTTOM, deci y crește în sus.
        zoneButtonOffset = (zoneButtonOffset - deltaY)
            .coerceIn(0f, (screenHeight - params.height).toFloat().coerceAtLeast(0f))
        val newY = zoneButtonOffset.roundToInt()
        if (newY != params.y) {
            params.y = newY
            safeUpdateLayout(view, params)
        }
    }

    private fun startZoneEditing() {
        if (editor != null || overlayView == null) return
        if (SettingsRepository.current.mode != ProtectionMode.SPOTLIGHT) {
            SettingsRepository.update { it.copy(mode = ProtectionMode.SPOTLIGHT) }
        }

        val overlay = ZoneEditorOverlay(this, SettingsRepository.current, this)
        val params = OverlayCompat.createLayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            touchable = true,
            // Focalizabilă ca butonul Înapoi să poată anula editarea.
            focusable = true,
            title = "PrivacyGuard zone editor",
        )
        try {
            windowManager.addView(overlay.root, params)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nu pot deschide editorul de zonă", e)
            return
        }
        editor = overlay
        // Editorul are propriul fundal întunecat; filtrul rămâne ascuns până la final.
        overlayView?.visibility = View.INVISIBLE
        removeZoneButton()
        removeHandle()
    }

    override fun onEditorDone(result: ZoneEditorView.Result?) {
        if (result != null) {
            SettingsRepository.update { s ->
                s.copy(
                    mode = ProtectionMode.SPOTLIGHT,
                    zoneShape = result.shape,
                    zoneRect = result.rect,
                    zonePath = result.points,
                )
            }
        }
        closeEditor()
    }

    override fun onEditorCancel() {
        closeEditor()
    }

    private fun closeEditor() {
        val current = editor ?: return
        runCatching { windowManager.removeView(current.root) }
        editor = null
        overlayView?.visibility = View.VISIBLE
        updateZoneButton(SettingsRepository.current)
    }

    // ---------- Utilitare ----------

    private fun safeUpdateLayout(view: View, params: WindowManager.LayoutParams) {
        if (!view.isAttachedToWindow) return
        runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "updateViewLayout a eșuat", it) }
    }

    override fun onDestroy() {
        settingsJob?.cancel()
        settingsJob = null
        editor?.let { runCatching { windowManager.removeView(it.root) } }
        editor = null
        removeZoneButton()
        removeHandle()
        overlayView?.let { view ->
            view.onSizeChangedListener = null
            runCatching { windowManager.removeView(view) }
        }
        overlayView = null
        overlayParams = null
        SettingsRepository.persist()
        running.value = false
        PrivacyTileService.requestUpdate(this)
        super.onDestroy()
    }
}
