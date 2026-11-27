package com.bilimusic.player

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.bilimusic.player.data.BiliRepository
import com.bilimusic.player.data.LocalDb
import com.bilimusic.player.data.Settings
import com.bilimusic.player.net.BiliClient
import com.bilimusic.player.player.BluetoothMonitor

object AppVisibility {
    @Volatile var isForeground: Boolean = false
}

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        BluetoothMonitor.init(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0

            override fun onActivityStarted(activity: Activity) {
                started++
                AppVisibility.isForeground = true
            }

            override fun onActivityStopped(activity: Activity) {
                started = (started - 1).coerceAtLeast(0)
                AppVisibility.isForeground = started > 0
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        com.bilimusic.player.util.Diag.log(
            "App.onCreate model=${android.os.Build.MODEL} sdk=${android.os.Build.VERSION.SDK_INT} abi=${android.os.Build.SUPPORTED_ABIS.firstOrNull()}"
        )
    }
}

object ServiceLocator {
    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val context: Context get() = appContext
    val settings: Settings by lazy { Settings(appContext) }
    val db: LocalDb by lazy { LocalDb(appContext) }
    val client: BiliClient by lazy { BiliClient(settings) }
    val muYun: com.bilimusic.player.net.MuYunClient by lazy { com.bilimusic.player.net.MuYunClient() }
    val repo: BiliRepository by lazy { BiliRepository(client, db, muYun) }
}
