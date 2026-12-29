package com.wassalni.berma;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** بتفضل شغالة طول ما السائق متاح (أو العميل عنده طلب)، وترن لما ييجي طلب. */
public class RingService extends Service {
    static final String CH_ON = "online", CH_RING = "ring2", CH_MSG = "msg";
    static final int ID_ON = 1, ID_RING = 2, ID_MSG = 3;
    static final String STOP_RING = "stopRing", TEST = "test", PUSH = "push";
    static RingActivity screen;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<ListenerRegistration> regs = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();
    private final Map<String, String> jobs = new HashMap<>();
    private PowerManager.WakeLock lock;
    private MediaPlayer player;
    private String ringing, listenKey = "";
    private boolean firstOpen, firstJobs, warned;
    private final Set<String> openNow = new HashSet<>(), handled = new HashSet<>();
    private int oldVolume = -1;
    private final Runnable quiet = () -> stopRing(false);
    private final Runnable retry = () -> { listenKey = ""; refresh(); };

    static void start(Context c) { send(c, null); }
    static void send(Context c, String action) {
        Intent i = new Intent(c, RingService.class).setAction(action);
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }
        catch (Exception e) { Log.w("WB", "start", e); }
    }

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(CH_ON, "حالة الاتصال", NotificationManager.IMPORTANCE_LOW));
        NotificationChannel r = new NotificationChannel(CH_RING, "رن الطلبات الجديدة", NotificationManager.IMPORTANCE_HIGH);
        r.setSound(null, null); r.enableVibration(false); r.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        m.createNotificationChannel(r);
        NotificationChannel g = new NotificationChannel(CH_MSG, "تحديثات طلبك", NotificationManager.IMPORTANCE_HIGH);
        g.enableVibration(true);
        m.createNotificationChannel(g);
    }
    static Notification.Builder builder(Context c, String ch) {
        channels(c);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
        return b.setSmallIcon(R.drawable.ic_n).setColor(0xff1d1a16);
    }
    static PendingIntent open(Context c, String hash, int code) {
        return PendingIntent.getActivity(c, code, new Intent(c, MainActivity.class).putExtra("hash", hash)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static void message(Context c, String text, String hash) {
        try {
            c.getSystemService(NotificationManager.class).notify(ID_MSG, builder(c, CH_MSG).setContentTitle("وصّلني برما").setContentText(text)
                .setDefaults(Notification.DEFAULT_ALL).setPriority(Notification.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(open(c, hash, 3)).build());
        } catch (Exception e) { Log.w("WB", "message", e); }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        foreground();
        String a = i == null ? null : i.getAction();
        // السائق داس «شوف الطلب» أو «تجاهل»: مايرنش تاني لنفس الطلب
        if (STOP_RING.equals(a)) { if (ringing != null) handled.add(ringing); stopRing(true); }
        if (PUSH.equals(a)) push(i);
        if (TEST.equals(a)) ring("test", "تجربة الرن", "كده الموبايل هيرن لما ييجي طلب", 12000);
        refresh();
        return START_STICKY;
    }

    private boolean online() { return Fb.prefs(this).getBoolean("online", false); }

    private void foreground() {
        boolean on = online();
        Notification n = builder(this, CH_ON).setContentTitle(on ? "إنت متاح" : "وصّلني برما")
            .setContentText(on && warned ? "الطلبات مش بتوصلك. دوس هنا وادخل بكلمة السر" : on ? "مستنيين طلبات، والموبايل هيرن أول ما ييجي طلب" : "بنتابع طلبك")
            .setOngoing(true).setContentIntent(open(this, on ? "driver" : "trips", 1)).build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(ID_ON, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(ID_ON, n);
        } catch (Exception e) { Log.w("WB", "fg", e); }
    }

    /** يطابق حالة الاتصال مع حالة السائق المحفوظة. */
    private void refresh() {
        boolean on = online(), keep = Fb.prefs(this).getBoolean("keep", false);
        if (!on) {
            clear(); listenKey = "";
            if (lock != null && lock.isHeld()) lock.release();
            if (!keep && ringing == null) { stopForeground(true); stopSelf(); }
            return;
        }
        if (lock == null) { lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wassalni:online"); lock.setReferenceCounted(false); }
        if (!lock.isHeld()) lock.acquire();
        Fb.init(this);
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        String vehicle = Fb.prefs(this).getString("vehicle", "");
        if (u == null || vehicle.isEmpty()) {
            // مكتوب «متاح» بس مفيش دخول، يعني الطلبات مش بتوصل. لازم السائق يعرف
            if (!warned) { warned = true; foreground(); message(this, "الطلبات مش بتوصلك. افتح التطبيق وادخل بكلمة السر", "driver"); }
            return;
        }
        if (warned) { warned = false; foreground(); }
        String key = u.getUid() + vehicle;
        if (key.equals(listenKey)) return;
        clear(); listenKey = key; firstOpen = firstJobs = true; Push.save(this);
        listen(u.getUid(), vehicle);
    }

    private void clear() { for (ListenerRegistration r : regs) r.remove(); regs.clear(); main.removeCallbacks(retry); }
    private void failed(Exception e) { Log.w("WB", "listen", e); main.removeCallbacks(retry); main.postDelayed(retry, 20000); }

    private void listen(String uid, String vehicle) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        regs.add(db.collection("drivers").document(uid).addSnapshotListener((d, e) -> {
            if (e != null) { failed(e); return; }
            if (d == null || d.getMetadata().isFromCache()) return;
            // الإدارة أوقفته، أو قفل «متاح» من موبايل تاني
            if (!Boolean.TRUE.equals(d.getBoolean("active")) || !Boolean.TRUE.equals(d.getBoolean("available"))) {
                Fb.prefs(this).edit().putBoolean("online", false).apply(); stopRing(true); refresh();
            }
        }));
        regs.add(db.collection("requests").whereEqualTo("status", "open").whereIn("vehicle", "taxi".equals(vehicle) ? java.util.Arrays.asList("taxi", "tuktuk") : java.util.Collections.singletonList(vehicle)).addSnapshotListener((s, e) -> {
            if (e != null) { failed(e); return; }
            if (s == null || s.getMetadata().isFromCache()) return;
            Set<String> now = new HashSet<>();
            for (DocumentSnapshot r : s.getDocuments()) {
                now.add(r.getId());
                if (uid.equals(r.getString("customerId"))) continue;
                if (!seen.add(r.getId())) continue;
                Number t = (Number) r.get("createdAt");
                if (firstOpen && (t == null || System.currentTimeMillis() - t.longValue() > 600000)) continue;
                boolean del = "delivery".equals(r.getString("service"));
                got(r.getId(), "live");
                ringOpen(r.getId(), del ? "طلب توصيل جديد" : "طلب رحلة جديد", place(r, "from") + "\n⬇\n" + place(r, "to") + ("now".equals(r.get("when")) ? "" : "\n(حجز بميعاد)"));
            }
            firstOpen = false; openNow.clear(); openNow.addAll(now);
            if (ringing != null && !"test".equals(ringing) && !now.contains(ringing)) stopRing(true);
        }));
        regs.add(db.collection("requests").whereEqualTo("driverId", uid).addSnapshotListener((s, e) -> {
            if (e != null) { failed(e); return; }
            if (s == null || s.getMetadata().isFromCache()) return;
            for (DocumentSnapshot r : s.getDocuments()) {
                String st = r.getString("status"), old = jobs.put(r.getId(), st == null ? "" : st);
                if (firstJobs) continue;
                if ("accepted".equals(st) && !"accepted".equals(old) && seen.add(r.getId() + "!")) ring(r.getId() + "!", "العميل اختار عرضك", r.getString("customerName") + "\n" + place(r, "from"), 20000);
                if ("cancelled".equals(st) && old != null && !"cancelled".equals(old)) { stopRing(true); message(this, "العميل لغى المشوار", "driver"); }
            }
            firstJobs = false;
            if (ringing != null && ringing.endsWith("!")) return;
        }));
    }

    /** طلب وصل عن طريق إشعار جوجل. لو وصل قبلها من الاتصال المباشر مايرنش مرتين. */
    private void push(Intent i) {
        String id = i.getStringExtra("id"), title = i.getStringExtra("title"), text = i.getStringExtra("text");
        if (id == null) return;
        if ("accepted".equals(i.getStringExtra("kind"))) { if (seen.add(id + "!")) ring(id + "!", title, text, 20000); return; }
        got(id, "push");
        if (seen.add(id)) { openNow.add(id); ringOpen(id, title, text); }
    }
    /** يسجّل إن الطلب وصل للموبايل ده. */
    private void got(String id, String via) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) return;
        Map<String, Object> d = new HashMap<>(); d.put("at", System.currentTimeMillis()); d.put("via", via);
        FirebaseFirestore.getInstance().collection("requests").document(id).collection("got").document(u.getUid()).set(d)
            .addOnCompleteListener(t -> Log.i("WB", "GOT " + via + " " + t.isSuccessful()));
    }
    /** يرن، ولو السائق ماخدش باله والطلب لسه مفتوح يرن مرة تانية بعد دقيقة. */
    private void ringOpen(String id, String title, String text) {
        ring(id, title, text, 35000);
        main.postDelayed(() -> {
            FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
            if (u == null || !online() || handled.contains(id) || !openNow.contains(id)) return;
            FirebaseFirestore.getInstance().collection("requests").document(id).collection("offers").document(u.getUid()).get().addOnSuccessListener(o -> {
                if (!o.exists() && ringing == null && openNow.contains(id) && !handled.contains(id)) { Log.i("WB", "AGAIN"); ring(id, title, text, 35000); }
            });
        }, 60000);
    }
    private static String place(DocumentSnapshot r, String k) { Object t = r.get(k + ".text"); return t == null ? "" : String.valueOf(t); }

    private void ring(String id, String title, String text, int ms) {
        stopRing(true);
        ringing = id;
        Log.i("WB", "RING " + title);
        Intent si = new Intent(this, RingActivity.class).putExtra("title", title).putExtra("text", text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent full = PendingIntent.getActivity(this, 5, si, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent no = PendingIntent.getService(this, 6, new Intent(this, RingService.class).setAction(STOP_RING), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = builder(this, CH_RING).setContentTitle(title).setContentText(text.replace("\n⬇\n", " ← ").replace('\n', ' ')).setStyle(new Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_CALL).setPriority(Notification.PRIORITY_MAX).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setFullScreenIntent(full, true).setContentIntent(open(this, "driver", 4)).setAutoCancel(true)
            .addAction(new Notification.Action.Builder(null, "شوف الطلب", open(this, "driver", 4)).build())
            .addAction(new Notification.Action.Builder(null, "تجاهل", no).build()).build();
        try { getSystemService(NotificationManager.class).notify(ID_RING, n); } catch (Exception e) { Log.w("WB", "ring", e); }
        try {
            Uri u = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            player = new MediaPlayer();
            // صوت المنبّه: بيشتغل حتى لو الموبايل صامت
            android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
            int s = android.media.AudioManager.STREAM_ALARM, now = am.getStreamVolume(s), want = Math.round(am.getStreamMaxVolume(s) * .85f);
            if (now < want) { oldVolume = now; am.setStreamVolume(s, want, 0); }
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            player.setDataSource(this, u); player.setLooping(true); player.prepare(); player.start();
        } catch (Exception e) { Log.w("WB", "sound", e); }
        try {
            Vibrator v = getSystemService(Vibrator.class); long[] p = {0, 700, 500};
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(p, 0)); else v.vibrate(p, 0);
        } catch (Exception e) { Log.w("WB", "vib", e); }
        main.postDelayed(quiet, ms);
    }

    /** @param drop يشيل الإشعار كمان. لو خلص وقت الرن لوحده الإشعار بيفضل موجود. */
    private void stopRing(boolean drop) {
        main.removeCallbacks(quiet);
        if (player != null) { try { player.stop(); } catch (Exception ignored) {} player.release(); player = null; }
        if (oldVolume >= 0) { try { getSystemService(android.media.AudioManager.class).setStreamVolume(android.media.AudioManager.STREAM_ALARM, oldVolume, 0); } catch (Exception ignored) {} oldVolume = -1; }
        try { getSystemService(Vibrator.class).cancel(); } catch (Exception ignored) {}
        if (drop) getSystemService(NotificationManager.class).cancel(ID_RING);
        boolean was = ringing != null; ringing = null;
        if (screen != null) screen.finish();
        if (was && !online() && !Fb.prefs(this).getBoolean("keep", false)) { stopForeground(true); stopSelf(); }
    }

    @Override public void onDestroy() {
        clear(); stopRing(false); if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }
}
