package com.starmoor.sensedark

import android.app.Application
import com.topjohnwu.superuser.Shell

class SenseDarkApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: SenseDarkApp
            private set

        init {
            Shell.enableVerboseLogging = BuildConfig.DEBUG
            Shell.setDefaultBuilder(
                Shell.Builder.create()
                    .setTimeout(10)
            )
        }
    }
}
