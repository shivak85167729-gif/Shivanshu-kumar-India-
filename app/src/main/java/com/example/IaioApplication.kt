package com.example

import android.app.Application
import com.example.firebase.ensureFirebaseAppInitialized

/**
 * Application entry point ensuring default [com.google.firebase.FirebaseApp] is initialized
 * at process startup.
 *
 * Note: Firebase App Check is intentionally NOT configured here; it is configured in
 * [MainActivity.onCreate] with the launch Intent so debug tokens passed via Intent extras
 * are captured accurately.
 */
class IaioApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ensureFirebaseAppInitialized(this)
    }
}
