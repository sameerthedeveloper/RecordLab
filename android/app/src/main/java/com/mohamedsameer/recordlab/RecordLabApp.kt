package com.mohamedsameer.recordlab

import android.app.Application
import com.mohamedsameer.recordlab.services.AppModel
import com.mohamedsameer.recordlab.services.SubscriptionStore
import com.mohamedsameer.recordlab.ui.Router

class RecordLabApp : Application() {
    lateinit var model: AppModel
        private set
    lateinit var plans: SubscriptionStore
        private set
    /** Navigation state; lives with the process so it survives activity recreation. */
    val router = Router()

    override fun onCreate() {
        super.onCreate()
        instance = this
        model = AppModel(this)
        plans = SubscriptionStore(this)
    }

    companion object {
        lateinit var instance: RecordLabApp
            private set
    }
}
