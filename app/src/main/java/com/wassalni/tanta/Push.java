package com.wassalni.tanta;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.HashMap;
import java.util.Map;

/** إشعار من جوجل بيصحّي الموبايل حتى لو التطبيق اتقفل. */
public class Push extends FirebaseMessagingService {
    @Override public void onNewToken(String t) { save(this); }
    @Override public void onMessageReceived(RemoteMessage m) { handle(this, m.getData()); }

    static void handle(Context c, Map<String, String> d) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null || d.get("id") == null || !u.getUid().equals(d.get("uid"))) { Log.i("WB", "PUSH ignored"); return; }
        // السيرفر بيبعت للمتاحين بس، فلو الموبايل نسي إنه متاح بيفتكر من هنا
        if (d.get("vehicle") != null) Fb.prefs(c).edit().putBoolean("online", true).putString("vehicle", d.get("vehicle")).apply();
        Log.i("WB", "PUSH got");
        Intent i = new Intent(c, RingService.class).setAction(RingService.PUSH);
        for (String k : new String[]{"id", "title", "text", "kind"}) i.putExtra(k, d.get(k));
        try { if (android.os.Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }
        catch (Exception e) { Log.w("WB", "push", e); RingService.message(c, d.get("title") + ": " + d.get("text"), "driver"); }
    }

    /** عنوان الموبايل عند جوجل، بيتحفظ لحساب السائق والسيرفر بس اللي بيقراه. */
    static void save(Context c) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) return;
        try {
            FirebaseMessaging.getInstance().getToken().addOnCompleteListener(t -> {
                Log.i("WB", "TOKEN " + t.isSuccessful() + (t.isSuccessful() ? "" : " " + t.getException()));
                if (!t.isSuccessful()) return;
                Map<String, Object> d = new HashMap<>();
                d.put("token", t.getResult()); d.put("v", BuildConfig.VERSION_CODE); d.put("at", System.currentTimeMillis());
                FirebaseFirestore.getInstance().collection("tokens").document(u.getUid()).set(d).addOnCompleteListener(x -> Log.i("WB", "SAVED " + x.isSuccessful()));
            });
        } catch (Exception e) { Log.w("WB", "token", e); }
    }
}
