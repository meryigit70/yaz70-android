package com.example.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Manually initializes Firebase using [FirebaseOptions.Builder] without requiring google-services.json,
 * connecting directly to the Yaz70 Firestore project.
 */
object FirebaseProvider {

  private const val FIREBASE_APP_NAME = "yaz70_cloud_printer_app"
  private const val FIREBASE_APPLICATION_ID = "1:86082662786:web:aa09d24bee0b901d2b5f9b"
  private const val FIREBASE_API_KEY = "AIzaSyDvvEEHMNp67phXoFDbUinp0iUzGo-KL_w"
  private const val FIREBASE_PROJECT_ID = "yaz70-f77dd"

  @Volatile private var cachedFirestore: FirebaseFirestore? = null

  fun getFirestore(context: Context): FirebaseFirestore {
    cachedFirestore?.let { return it }

    synchronized(this) {
      cachedFirestore?.let { return it }

      val appContext = context.applicationContext
      val firebaseApp =
        FirebaseApp.getApps(appContext).firstOrNull { it.name == FIREBASE_APP_NAME }
          ?: run {
            val options =
              FirebaseOptions.Builder()
                .setApplicationId(FIREBASE_APPLICATION_ID)
                .setApiKey(FIREBASE_API_KEY)
                .setProjectId(FIREBASE_PROJECT_ID)
                .build()
            FirebaseApp.initializeApp(appContext, options, FIREBASE_APP_NAME)
          }

      return FirebaseFirestore.getInstance(firebaseApp).also { cachedFirestore = it }
    }
  }
}
