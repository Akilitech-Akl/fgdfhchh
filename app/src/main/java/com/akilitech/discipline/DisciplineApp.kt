package com.akilitech.discipline

import android.app.Application
import com.akilitech.discipline.data.Store

class DisciplineApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}
