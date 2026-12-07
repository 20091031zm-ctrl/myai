package com.myai.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public class Pop {
    static View cur;
    static Handler h = new Handler(Looper.getMainLooper());

    public static void show(final Context c, final String name, final String text) {
        h.post(new Runnable() {
            public void run() {
                try {
                    if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(c)) return;
                    final WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
                    if (cur != null) {
                        try {
                            wm.removeView(cur);
                        } catch (Throwable e) {
                        }
                        cur = null;
                    }
                    float d = c.getResources().getDisplayMetrics().density;
                    final LinearLayout box = new LinearLayout(c);
                    box.setOrientation(LinearLayout.VERTICAL);
                    int pad = (int) (14 * d);
                    box.setPadding(pad, pad, pad, pad);
                    GradientDrawable bg = new GradientDrawable();
                    bg.setColor(Color.parseColor("#F5FFFFFF"));
                    bg.setCornerRadius(18 * d);
                    bg.setStroke((int) (1 * d), Color.parseColor("#33000000"));
                    box.setBackground(bg);
                    TextView t1 = new TextView(c);
                    t1.setText(name);
                    t1.setTextSize(13);
                    t1.setTextColor(Color.parseColor("#888888"));
                    TextView t2 = new TextView(c);
                    t2.setText(text);
                    t2.setTextSize(16);
                    t2.setTextColor(Color.parseColor("#222222"));
                    t2.setMaxLines(4);
                    box.addView(t1);
                    box.addView(t2);
                    int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
                    int w = c.getResources().getDisplayMetrics().widthPixels - (int) (24 * d);
                    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, WindowManager.LayoutParams.WRAP_CONTENT, type,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
                    lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                    lp.y = (int) (48 * d);
                    box.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            try {
                                wm.removeView(box);
                            } catch (Throwable e) {
                            }
                            if (cur == box) cur = null;
                            try {
                                Intent i = new Intent(c, MainActivity.class);
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                                c.startActivity(i);
                            } catch (Throwable e) {
                            }
                        }
                    });
                    wm.addView(box, lp);
                    cur = box;
                    h.postDelayed(new Runnable() {
                        public void run() {
                            try {
                                if (cur == box) {
                                    wm.removeView(box);
                                    cur = null;
                                }
                            } catch (Throwable e) {
                            }
                        }
                    }, 10000);
                } catch (Throwable e) {
                }
            }
        });
    }
}
