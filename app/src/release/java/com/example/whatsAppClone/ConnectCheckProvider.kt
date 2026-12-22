package com.example.whatsAppClone

import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

internal fun connectCheckProvider() = PlayIntegrityAppCheckProviderFactory.getInstance()
