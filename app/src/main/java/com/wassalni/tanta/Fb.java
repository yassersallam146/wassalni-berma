package com.wassalni.tanta;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

final class Fb {
    static synchronized void init(Context c) {
        if (!FirebaseApp.getApps(c).isEmpty()) return;
        FirebaseApp.initializeApp(c.getApplicationContext(), new FirebaseOptions.Builder()
            .setApiKey("AIzaSyB8Mcn4iI6BV-5GH-xG1BHNyjofuUbE1cQ").setProjectId("wassalni-tanta")
            .setApplicationId("1:661495077823:web:d93d0ed0b70f3ae5771f0a").setGcmSenderId("661495077823").build());
        if (BuildConfig.EMU) {
            FirebaseAuth.getInstance().useEmulator("10.0.2.2", 9099);
            FirebaseFirestore.getInstance().useEmulator("10.0.2.2", 8080);
        }
    }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("wb", Context.MODE_PRIVATE); }
}
