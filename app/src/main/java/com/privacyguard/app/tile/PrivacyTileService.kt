package com.privacyguard.app.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.privacyguard.app.MainActivity
import com.privacyguard.app.R
import com.privacyguard.app.TileLaunchActivity
import com.privacyguard.app.data.ProtectionMode
import com.privacyguard.app.data.SettingsRepository
import com.privacyguard.app.overlay.OverlayCompat
import com.privacyguard.app.overlay.OverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Butonul din Setări rapide: pornește / oprește filtrul fără a deschide aplicația.
 * Ascultă starea doar cât timp panoul de Setări rapide este deschis.
 */
class PrivacyTileService : TileService() {

    companion object {
        /** Cere sistemului să reîmprospăteze butonul (de ex. după oprirea din notificare). */
        fun requestUpdate(context: Context) {
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, PrivacyTileService::class.java),
                )
            }
        }
    }

    private var listeningScope: CoroutineScope? = null

    override fun onTileAdded() {
        super.onTileAdded()
        render(OverlayService.isRunning.value, SettingsRepository.current.mode)
    }

    override fun onStartListening() {
        super.onStartListening()
        listeningScope?.cancel()
        listeningScope = MainScope().also { scope ->
            scope.launch {
                combine(OverlayService.isRunning, SettingsRepository.settings) { running, settings ->
                    running to settings.mode
                }
                    .distinctUntilChanged()
                    .collect { (running, mode) -> render(running, mode) }
            }
        }
    }

    override fun onStopListening() {
        listeningScope?.cancel()
        listeningScope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked && !OverlayService.isRunning.value) {
            // Pornirea cere deblocare; oprirea merge și pe ecranul blocat.
            unlockAndRun { toggle() }
        } else {
            toggle()
        }
    }

    private fun toggle() {
        if (OverlayService.isRunning.value) {
            OverlayService.stop(this)
            render(false, SettingsRepository.current.mode)
            return
        }

        if (!OverlayCompat.canDrawOverlays(this)) {
            // Fără permisiune: deschide aplicația, unde utilizatorul o poate acorda.
            launchActivity(Intent(this, MainActivity::class.java))
            return
        }

        if (OverlayService.start(this)) {
            render(true, SettingsRepository.current.mode)
        } else {
            // Android 14/15 pot refuza pornirea unui serviciu în prim-plan din
            // fundal; o activitate invizibilă îl pornește din prim-plan.
            launchActivity(Intent(this, TileLaunchActivity::class.java))
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchActivity(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun render(running: Boolean, mode: ProtectionMode) {
        val tile = qsTile ?: return
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_shield)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (running) getString(mode.shortLabelRes) else getString(R.string.tile_off)
        }
        tile.updateTile()
    }
}
