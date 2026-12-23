package com.liquidglass.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Isolated :recovery process activity that ensures the launcher can NEVER get
 * stuck in an infinite crash loop on any device (including budget OEM ROMs).
 */
public final class SafeCrashActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String report = getIntent() != null ? getIntent().getStringExtra("crash_report") : null;
        if (report == null || report.isEmpty()) {
            report = GlassApplication.getLastCrashLog(this);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0E172A);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 84, 48, 64);

        TextView title = new TextView(this);
        title.setText("Liquid Glass Safe Mode");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        TextView msg = new TextView(this);
        msg.setText("A display or device error was caught safely so your phone stays usable. Tap below to restart in Safe Lite Mode or switch Home app.");
        msg.setTextColor(0xCCDDEEFF);
        msg.setTextSize(14);
        msg.setPadding(0, 20, 0, 32);
        box.addView(msg);

        addBtn(box, "Restart in Safe Lite Mode (4GB RAM Friendly)", 0xFF10B981, () -> {
            Prefs p = new Prefs(this);
            p.setPerfMode(Prefs.PERF_LITE);
            p.setDynamicFxStyle(Prefs.FX_NONE);
            p.setIconAnimStyle(Prefs.ANIM_OFF);
            p.bumpSettingsRevision();
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        });

        addBtn(box, "Reset Settings & Retry", 0xFF3B82F6, () -> {
            new Prefs(this).resetAll();
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        });

        addBtn(box, "Open System Default Home Settings", 0xFF64748B, () -> {
            try {
                startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            } catch (Throwable ignored) {}
        });

        TextView logView = new TextView(this);
        logView.setText(report != null && !report.isEmpty() ? report : "No details captured.");
        logView.setTextColor(0xFF94A3B8);
        logView.setTextSize(11);
        logView.setPadding(0, 32, 0, 0);
        box.addView(logView);

        scroll.addView(box);
        setContentView(scroll);
    }

    private void addBtn(LinearLayout parent, String label, int color, Runnable r) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(24);
        b.setBackground(gd);
        b.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 132);
        lp.bottomMargin = 24;
        parent.addView(b, lp);
    }
}
