package com.myai.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import org.json.JSONArray;
import rikka.shizuku.Shizuku;

public class Lk {
    public static boolean ok(String p) {
        return p != null && p.length() > 0 && p.matches("[A-Za-z0-9._]+") && !Mon.safe(p);
    }

    static void waitBinder() {
        try {
            for (int k = 0; k < 10 && !Shizuku.pingBinder(); k++) Thread.sleep(300);
        } catch (Throwable e) {
        }
    }

    public static boolean up() {
        waitBinder();
        return Sh.run("id").startsWith("uid=");
    }

    static boolean has(JSONArray a, String p) {
        for (int i = 0; i < a.length(); i++) if (p.equals(a.optString(i))) return true;
        return false;
    }

    public static boolean lock(SharedPreferences sp, JSONArray bl) {
        if (!up()) return false;
        JSONArray done = new JSONArray();
        try {
            JSONArray old = new JSONArray(sp.getString("locked", "[]"));
            for (int i = 0; i < old.length(); i++) done.put(old.optString(i));
        } catch (Throwable e) {
        }
        for (int i = 0; i < bl.length(); i++) {
            String p = bl.optString(i);
            if (!ok(p)) continue;
            Sh.run("pm suspend --user 0 " + p);
            Sh.run("am force-stop " + p);
            if (!has(done, p)) done.put(p);
        }
        sp.edit().putString("locked", done.toString()).apply();
        return true;
    }

    public static String unlock(SharedPreferences sp) {
        waitBinder();
        JSONArray left = new JSONArray();
        int n = 0;
        try {
            JSONArray a = new JSONArray(sp.getString("locked", "[]"));
            for (int i = 0; i < a.length(); i++) {
                String p = a.optString(i);
                if (!p.matches("[A-Za-z0-9._]+")) continue;
                String r = Sh.run("pm unsuspend --user 0 " + p);
                if (r.startsWith("ERR")) left.put(p);
                else n++;
            }
        } catch (Throwable e) {
        }
        sp.edit().putString("locked", left.toString()).putLong("lockUntil", 0).apply();
        if (left.length() > 0) return "有" + left.length() + "个应用没解开（Shizuku 可能没在运行），打开 Shizuku 后再点一次「解锁全部应用」。";
        return "已解锁" + n + "个应用。";
    }

    public static void arm(Context c, long when) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            Intent i = new Intent(c, UnlockReceiver.class);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) fl |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(c, 77, i, fl);
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when + 2000, pi);
            else am.set(AlarmManager.RTC_WAKEUP, when + 2000, pi);
        } catch (Throwable e) {
        }
    }
}
