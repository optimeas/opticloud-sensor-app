package com.optimeas.opticloudsensor

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.optimeas.opticloudsensor.service.TransmissionService
import com.optimeas.opticloudsensor.storage.AppModel
import kotlinx.coroutines.flow.MutableStateFlow

class SensorApplication : Application() {
    /** Whether an activity of the app is visible. */
    private val foreground = MutableStateFlow(false)

    val appModel: AppModel by lazy { AppModel(this, foreground) }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0

            override fun onActivityStarted(activity: Activity) {
                foreground.value = ++started > 0
            }

            override fun onActivityStopped(activity: Activity) {
                foreground.value = --started > 0
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

            override fun onActivityResumed(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        TransmissionService.follow(this, appModel, foreground)
    }
}
