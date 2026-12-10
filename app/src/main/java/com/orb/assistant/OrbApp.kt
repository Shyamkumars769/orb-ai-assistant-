package com.orb.assistant

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Application entry point. Hilt builds the singleton graph (stores, security, brain,
 * dispatcher, updater) from [com.orb.assistant.di.AppModule] on first use.
 */
@HiltAndroidApp
class OrbApp : Application()
