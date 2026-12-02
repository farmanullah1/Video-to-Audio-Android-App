package com.example

import android.app.Application
import com.example.diagnostics.ErrorLogManager

class StudioApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ErrorLogManager.init(this)
    }
}
