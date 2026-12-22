package com.wassalni.berma;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** الشاشة اللي بتظهر والموبايل مقفول، زي المكالمة. */
public class RingActivity extends Activity {
    private TextView title, text;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        int p = dp(24);
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL); v.setPadding(p, p * 2, p, p); v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL); v.setBackgroundColor(0xffffc61a);
        LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL); mid.setGravity(Gravity.CENTER);
        title = label(34, true); text = label(24, false);
        mid.addView(title); mid.addView(text);
        v.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1));
        v.addView(button("شوف الطلب وابعت سعرك", 0xff0b7a4b, x -> {
            RingService.send(this, RingService.STOP_RING);
            if (Build.VERSION.SDK_INT >= 26) getSystemService(KeyguardManager.class).requestDismissKeyguard(this, null);
            startActivity(new Intent(this, MainActivity.class).putExtra("hash", "driver").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        }));
        v.addView(button("تجاهل", 0xff1d1a16, x -> { RingService.send(this, RingService.STOP_RING); finish(); }));
        setContentView(v);
        fill(getIntent());
        RingService.screen = this;
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); fill(i); }
    @Override protected void onDestroy() { if (RingService.screen == this) RingService.screen = null; super.onDestroy(); }

    private void fill(Intent i) { title.setText(i.getStringExtra("title")); text.setText(i.getStringExtra("text")); }
    private int dp(int d) { return Math.round(d * getResources().getDisplayMetrics().density); }
    private TextView label(int sp, boolean bold) {
        TextView t = new TextView(this); t.setTextSize(sp); t.setTextColor(0xff1d1a16); t.setGravity(Gravity.CENTER); t.setPadding(0, dp(12), 0, dp(12));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD); return t;
    }
    private Button button(String s, int color, View.OnClickListener l) {
        Button b = new Button(this); b.setText(s); b.setTextSize(20); b.setTextColor(0xffffffff); b.setTypeface(Typeface.DEFAULT_BOLD); b.setAllCaps(false);
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(14)); b.setBackground(g); b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(64)); p.topMargin = dp(12); b.setLayoutParams(p); return b;
    }
}
