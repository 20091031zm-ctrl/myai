package com.myai.app;

import android.content.SharedPreferences;
import org.json.JSONArray;

public class Lk {
    public static boolean ok(String p) {
        return p != null && p.length() > 0 && p.matches("[A-Za-z0-9._]+") && !Mon.safe(p);
    }

    public static void lock(SharedPreferences sp, JSONArray bl) {
        JSONArray done = new JSONArray();
        for (int i = 0; i < bl.length(); i++) {
            String p = bl.optString(i);
            if (!ok(p)) continue;
            Sh.run("pm suspend --user 0 " + p);
            Sh.run("am force-stop " + p);
            done.put(p);
        }
        sp.edit().putString("locked", done.toString()).apply();
    }

    public static void unlock(SharedPreferences sp) {
        try {
            JSONArray a = new JSONArray(sp.getString("locked", "[]"));
            for (int i = 0; i < a.length(); i++) {
                String p = a.optString(i);
                if (p.matches("[A-Za-z0-9._]+")) Sh.run("pm unsuspend --user 0 " + p);
            }
        } catch (Throwable e) {
        }
        sp.edit().putString("locked", "[]").putLong("lockUntil", 0).apply();
    }
}
