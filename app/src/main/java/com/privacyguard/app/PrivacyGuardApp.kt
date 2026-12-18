package com.privacyguard.app

import android.app.Application
import com.privacyguard.app.data.SettingsRepository
import com.privacyguard.app.overlay.NotificationHelper

class PrivacyGuardApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsRepository.init(this)
        NotificationHelper.createChannel(this)
    }
}
