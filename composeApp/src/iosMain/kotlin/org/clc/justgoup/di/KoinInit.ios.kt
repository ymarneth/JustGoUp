package org.clc.justgoup.di

/** Called once from `iOSApp.init`. Swift cannot use the default argument of [initKoin]. */
fun startKoinForIos() {
    initKoin()
}
