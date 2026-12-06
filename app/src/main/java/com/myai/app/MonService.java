package com.myai.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;

public class MonService extends Service {
    Handler h = new Handler(Looper.getMainLooper());
    long lastT = 0, lastPull = 0, lastBlockEv = 0, since = 0;
    String cur = "";
    boolean pulled = false;

    Runnable tick = new Runnable() {
        public void run() {
            try {
                step();
            } catch (Throwable e) {
            }
            h.postDelayed(this, 3000);
        }
    };

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        try {
            startFg();
        } catch (Throwable e) {
        }
        Mon.running = true;
        h.removeCallbacks(tick);
        h.post(tick);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        Mon.running = false;
        h.removeCallbacks(tick);
        super.onDestroy();
    }

    void startFg() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("mon", "监督", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, "mon");
        } else {
            b = new Notification.Builder(this);
        }
        b.setContentTitle("监督中").setContentText("TA 在看着你哦").setSmallIcon(android.R.drawable.ic_dialog_info);
        Notification n = b.build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    String ev(String type, String lab, int n, int max, int min) {
        try {
            return new JSONObject().put("type", type).put("label", lab).put("n", n).put("max", max).put("min", min).toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    void pullBack() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
    }

    void step() throws Exception {
        SharedPreferences sp = getSharedPreferences("mon", 0);
        JSONObject c = new JSONObject(sp.getString("cfg", "{}"));
        if (!c.optBoolean("on", false)) return;
        long now = System.currentTimeMillis();
        UsageStatsManager u = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        if (lastT == 0) lastT = now - 120000;
        long from = Math.max(lastT, now - 600000);
        UsageEvents evs = u.queryEvents(from, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (evs.hasNextEvent()) {
            evs.getNextEvent(e);
            long ts = e.getTimeStamp();
            if (ts <= lastT) continue;
            lastT = ts;
            int t = e.getEventType();
            if (t == 1) {
                String p = e.getPackageName();
                if (!p.equals(cur)) {
                    cur = p;
                    since = ts;
                    pulled = false;
                }
            } else if (t == 16) {
                cur = "";
            }
        }
        Mon.fgPkg = cur;
        Mon.fgLabel = Mon.label(this, cur);
        Mon.fgSince = since;

        boolean blocked = false;
        JSONArray bl = c.optJSONArray("block");
        if (bl != null) {
            for (int i = 0; i < bl.length(); i++) {
                if (cur.equals(bl.optString(i))) blocked = true;
            }
        }
        if (!blocked || Mon.safe(cur)) return;

        String lab = Mon.label(this, cur);
        int grace = c.optInt("grace", 20);
        int max = c.optInt("max", 3);
        int lockMin = c.optInt("lockMin", 30);
        long lockUntil = sp.getLong("lockUntil", 0);

        if (now < lockUntil) {
            if (now - lastPull > 3000) {
                lastPull = now;
                pullBack();
                if (now - lastBlockEv > 120000) {
                    lastBlockEv = now;
                    Mon.events.add(ev("blocked", lab, 0, 0, 0));
                }
            }
            return;
        }

        if (!pulled && now - since >= grace * 1000L) {
            pulled = true;
            lastPull = now;
            int strikes = sp.getInt("strikes", 0);
            if (now - sp.getLong("strikeT", 0) > 3600000L) strikes = 0;
            strikes++;
            SharedPreferences.Editor ed = sp.edit();
            ed.putInt("strikes", strikes).putLong("strikeT", now);
            if (strikes >= max) {
                ed.putLong("lockUntil", now + lockMin * 60000L).putInt("strikes", 0);
                Mon.events.add(ev("lock", lab, strikes, max, lockMin));
                final String pk = cur;
                new Thread(new Runnable() {
                    public void run() {
                        Sh.run("am force-stop " + pk);
                    }
                }).start();
            } else {
                Mon.events.add(ev("warn", lab, strikes, max, 0));
            }
            ed.apply();
            pullBack();
        }
    }
}
