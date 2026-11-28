package com.example

import android.app.Application
import com.example.data.KhatabaRepository

class KhatabaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        KhatabaRepository.ensureDefaultFirebaseApp(this)
    }
}
