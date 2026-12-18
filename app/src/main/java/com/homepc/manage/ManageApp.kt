package com.homepc.manage

import android.app.Application

class ManageApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!instrumented()) return
        filesDir.listFiles()?.forEach { file ->
            if (file.name == "workstation.json" || file.name == "local.json" || file.name == "shutdown.secret") {
                file.delete()
            }
        }
    }

    private fun instrumented(): Boolean = try {
        Class.forName("androidx.test.platform.app.InstrumentationRegistry")
        true
    } catch (_: ClassNotFoundException) {
        false
    }
}
