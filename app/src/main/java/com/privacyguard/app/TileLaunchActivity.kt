package com.privacyguard.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.privacyguard.app.overlay.OverlayCompat
import com.privacyguard.app.overlay.OverlayService

/**
 * Activitate transparentă, fără interfață, pornită din Quick Settings Tile.
 * Fiind în prim-plan, poate porni serviciul chiar și acolo unde sistemul
 * refuză pornirea lui direct din fundal. Se închide imediat.
 */
class TileLaunchActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val started = OverlayCompat.canDrawOverlays(this) && OverlayService.start(this)
        if (!started) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }
        finish()
    }
}
