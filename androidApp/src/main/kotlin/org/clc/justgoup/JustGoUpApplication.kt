package org.clc.justgoup

import android.app.Application
import org.clc.justgoup.di.initKoin
import org.koin.android.ext.koin.androidContext

class JustGoUpApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        initKoin {
            androidContext(this@JustGoUpApplication)
        }
    }
}
