package com.myai.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.webkit.JavascriptInterface;

public class Bridge2 {
    Context ctx;

    public Bridge2(Context c) {
        ctx = c;
    }

    SharedPreferences sp() {
        return ctx.getSharedPreferences("mon", 0);
    }

    @JavascriptInterface
    public String pending() {
        return MonService.takePending(ctx);
    }

    @JavascriptInterface
    public void cfg(String json) {
        sp().edit().putString("cfg", json).apply();
    }

    @JavascriptInterface
    public void start() {
        try {
            Intent i = new Intent(ctx, MonService.class);
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
        } catch (Throwable t) {
        }
    }

    @JavascriptInterface
    public void stop() {
        try {
            ctx.stopService(new Intent(ctx, MonService.class));
        } catch (Throwable t) {
        }
    }

    @JavascriptInterface
    public void unlockAll() {
        new Thread(new Runnable() {
            public void run() {
                Lk.unlock(sp());
            }
        }).start();
    }

    @JavascriptInterface
    public void unlockExpired() {
        new Thread(new Runnable() {
            public void run() {
                SharedPreferences s = sp();
                if (System.currentTimeMillis() >= s.getLong("lockUntil", 0) && !s.getString("locked", "[]").equals("[]")) Lk.unlock(s);
            }
        }).start();
    }

    @JavascriptInterface
    public String shTest() {
        return Sh.run("id");
    }
}
