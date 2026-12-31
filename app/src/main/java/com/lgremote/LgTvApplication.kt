package com.lgremote

import android.app.Application
import com.lgremote.data.storage.SettingsRepository
import com.lgremote.data.storage.TvProfileRepository
import com.lgremote.data.tv.LgTvController

class LgTvApplication : Application() {
    val tvProfiles: TvProfileRepository by lazy { TvProfileRepository(this) }
    val controller: LgTvController by lazy { LgTvController(this, tvProfiles) }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }
}
