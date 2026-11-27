package com.recall.app

import android.content.Context
import android.content.pm.PackageManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

internal object AppCheckInstaller {

    fun install(context: Context, app: FirebaseApp) {
        seedDebugSecretIfConfigured(context, app)
        Firebase.appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
    }

    private fun seedDebugSecretIfConfigured(context: Context, app: FirebaseApp) {
        val secret = runCatching {
            val appInfo = context.packageManager.getApplicationInfo(
                context.packageName,
                PackageManager.GET_META_DATA
            )
            appInfo.metaData?.getString("firebase_app_check_debug_secret")?.trim().orEmpty()
        }.getOrDefault("")

        if (secret.isNotBlank()) {
            val prefsName = "com.google.firebase.appcheck.debug.store.${app.persistenceKey}"
            context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                .edit()
                .putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", secret)
                .apply()
        }
    }
}
