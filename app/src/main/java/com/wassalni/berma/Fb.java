package com.wassalni.berma;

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
            .setApiKey("AIzaSyCzDhmSrlz_ZyDLXEtjwK8icC2Nmcq3CZA").setProjectId("wassalni-berma")
            .setApplicationId("1:1031282926280:web:144a2ecb71a9c32484fbfd").setGcmSenderId("1031282926280").build());
        if (BuildConfig.EMU) {
            FirebaseAuth.getInstance().useEmulator("10.0.2.2", 9099);
            FirebaseFirestore.getInstance().useEmulator("10.0.2.2", 8080);
        }
    }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("wb", Context.MODE_PRIVATE); }
}
