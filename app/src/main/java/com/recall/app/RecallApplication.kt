package com.recall.app

import android.app.Application
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.recall.app.di.RecallContainer

class RecallApplication : Application() {

    lateinit var container: RecallContainer
        private set

    override fun onCreate() {
        super.onCreate()
        initFirebaseSafely()
        container = RecallContainer(this)
    }

    private fun initFirebaseSafely() {
        runCatching {
            val app = FirebaseApp.initializeApp(this)
                ?: FirebaseApp.getApps(this).firstOrNull()
            if (app == null) {
                Log.i(TAG, "Firebase config not present yet; running in local-first mode.")
                return
            }
            if (BuildConfig.DEBUG) {
                Firebase.appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
            } else {
                Firebase.appCheck.installAppCheckProviderFactory(
                    PlayIntegrityAppCheckProviderFactory.getInstance()
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "Firebase/AppCheck init skipped: ${err.message}")
        }
    }

    companion object {
        private const val TAG = "RecallApplication"
    }
}
