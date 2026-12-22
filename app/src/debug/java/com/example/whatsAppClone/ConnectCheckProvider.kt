package com.example.whatsAppClone

import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

internal fun connectCheckProvider() = DebugAppCheckProviderFactory.getInstance()
