package dev.flowtap

import android.app.Application
import dev.flowtap.data.Store

class FlowApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        dev.flowtap.data.ShopDb.init(this)
        dev.flowtap.engine.RunRecorder.init(this)
    }
}
