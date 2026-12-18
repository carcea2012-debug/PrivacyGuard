package com.privacyguard.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.privacyguard.app.overlay.OverlayCompat
import com.privacyguard.app.overlay.OverlayService

/**
 * Activitate transparentă, fără interfață, pornită din Quick Settings Tile sau din
 * acțiunea „Desenează zona” a notificării. Fiind în prim-plan, poate porni serviciul
 * chiar și acolo unde sistemul refuză pornirea lui direct din fundal. Se închide imediat,
 * iar dedesubt rămâne aplicația pe care o folosea utilizatorul.
 */
class TileLaunchActivity : Activity() {

    companion object {
        const val ACTION_EDIT_ZONE = "com.privacyguard.app.action.LAUNCH_EDIT_ZONE"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val editZone = intent?.action == ACTION_EDIT_ZONE
        val started = OverlayCompat.canDrawOverlays(this) &&
            if (editZone) OverlayService.editZone(this) else OverlayService.start(this)
        if (!started) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }
        finish()
    }
}
