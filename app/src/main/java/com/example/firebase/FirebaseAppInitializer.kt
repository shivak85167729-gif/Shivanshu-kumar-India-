package com.example.firebase

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

private const val TAG = "FirebaseAppInit"
private val firebaseInitLock = Any()

/**
 * Guarantees that the default [FirebaseApp] is initialized in the current process.
 *
 * Uses the standard resource-based initialization first and falls back to explicit
 * string-resource lookup via [FirebaseOptions.Builder] so initialization remains
 * resilient even if [com.google.firebase.provider.FirebaseInitProvider] or
 * Play Services string resolution did not populate the default instance yet.
 */
fun ensureFirebaseAppInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context

    existingDefaultApp(appContext)?.let { return it }

    synchronized(firebaseInitLock) {
        existingDefaultApp(appContext)?.let { return it }

        val standardInit = try {
            FirebaseApp.initializeApp(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Standard FirebaseApp.initializeApp threw an exception", e)
            null
        }
        if (standardInit != null) {
            Log.d(TAG, "Default FirebaseApp initialized via standard resource config.")
            return standardInit
        }

        val fallbackOptions = buildFirebaseOptionsFromResources(appContext)
        if (fallbackOptions == null) {
            Log.e(
                TAG,
                "Firebase resources missing (google_app_id / google_api_key). " +
                    "Verify app/google-services.json matches ${appContext.packageName}."
            )
            return null
        }

        return try {
            val initialized = FirebaseApp.initializeApp(appContext, fallbackOptions)
            Log.d(TAG, "Default FirebaseApp initialized via explicit FirebaseOptions fallback.")
            initialized
        } catch (e: IllegalStateException) {
            // In case another thread registered [DEFAULT] concurrently
            existingDefaultApp(appContext) ?: run {
                Log.e(TAG, "Failed to initialize FirebaseApp with fallback options", e)
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error initializing FirebaseApp", e)
            null
        }
    }
}

internal fun buildFirebaseOptionsFromResources(context: Context): FirebaseOptions? {
    val appId = resolveStringResource(context, "google_app_id")
    val apiKey = resolveStringResource(context, "google_api_key")
    if (appId.isNullOrBlank() || apiKey.isNullOrBlank()) {
        return null
    }

    val builder = FirebaseOptions.Builder()
        .setApplicationId(appId)
        .setApiKey(apiKey)

    resolveStringResource(context, "project_id")
        ?.takeIf { it.isNotBlank() }
        ?.let { builder.setProjectId(it) }

    resolveStringResource(context, "gcm_defaultSenderId")
        ?.takeIf { it.isNotBlank() }
        ?.let { builder.setGcmSenderId(it) }

    resolveStringResource(context, "google_storage_bucket")
        ?.takeIf { it.isNotBlank() }
        ?.let { builder.setStorageBucket(it) }

    resolveStringResource(context, "firebase_database_url")
        ?.takeIf { it.isNotBlank() }
        ?.let { builder.setDatabaseUrl(it) }

    resolveStringResource(context, "recaptcha_site_key")
        ?.takeIf { it.isNotBlank() }
        ?.let { builder.setRecaptchaSiteKey(it) }

    return builder.build()
}

internal fun resolveStringResource(context: Context, resourceName: String): String? {
    val packagesToTry = linkedSetOf(context.packageName, "com.example")
    for (pkg in packagesToTry) {
        val resId = context.resources.getIdentifier(resourceName, "string", pkg)
        if (resId != 0) {
            return runCatching { context.getString(resId) }.getOrNull()
        }
    }
    return null
}

private fun existingDefaultApp(context: Context): FirebaseApp? {
    return FirebaseApp.getApps(context)
        .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
}
