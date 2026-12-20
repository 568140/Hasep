package com.calculator.vault

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class VaultApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setProjectId(getString(R.string.firebase_project_id))
                .setApplicationId(getString(R.string.firebase_app_id))
                .setApiKey(getString(R.string.firebase_api_key))
                .setStorageBucket(getString(R.string.firebase_storage_bucket))
                .setGcmSenderId(getString(R.string.firebase_messaging_sender_id))
                .build()
            FirebaseApp.initializeApp(this, options)
        }
        instance = this
        val db = firestore
        val settings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
            .build()
        runCatching { db.firestoreSettings = settings }
    }

    val firestore: FirebaseFirestore by lazy {
        val dbId = getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(FirebaseApp.getInstance(), dbId)
    }

    companion object {
        lateinit var instance: VaultApp
            private set
    }
}
