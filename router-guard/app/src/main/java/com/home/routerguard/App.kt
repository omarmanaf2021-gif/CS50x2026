package com.home.routerguard

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        Notify.createChannels(this)
    }
}
