package com.example.whatsAppClone

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class WhatsAppCloneApplication: Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.CONNECT_CLOUD_AI) {
            com.google.firebase.appcheck.FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                connectCheckProvider()
            )
        }
        com.example.whatsAppClone.data.PeopleStore.start(this)
        com.google.firebase.auth.FirebaseAuth.getInstance().addAuthStateListener { auth ->
            auth.currentUser?.uid?.let { uid ->
                // Versions up to 1.4.1 published the phone number in the readable profile.
                com.google.firebase.database.FirebaseDatabase.getInstance()
                    .getReference("users").child(uid).child("phoneNumber").removeValue()
                com.example.whatsAppClone.data.scheduleSync(this, uid)
                com.example.whatsAppClone.workspace.restoreWorkspace(this, uid)
            }
        }
    }

}