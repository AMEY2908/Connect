package com.example.whatsAppClone

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class WhatsAppCloneApplication: Application() {
    override fun onCreate() {
        super.onCreate()
        com.google.firebase.auth.FirebaseAuth.getInstance().addAuthStateListener { auth ->
            auth.currentUser?.uid?.let { com.example.whatsAppClone.data.scheduleSync(this, it) }
        }
    }

}