package com.myai.app;

import android.content.Context;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentLinkedQueue;

public class Mon {
    public static final ConcurrentLinkedQueue<String> events = new ConcurrentLinkedQueue<String>();
    public static volatile String fgPkg = "";
    public static volatile String fgLabel = "";
    public static volatile long fgSince = 0;
    public static volatile boolean running = false;
    private static final ArrayList<String[]> notifs = new ArrayList<String[]>();

    public static synchronized void addNotif(String[] n) {
        notifs.add(n);
        while (notifs.size() > 80) notifs.remove(0);
    }

    public static synchronized ArrayList<String[]> getNotifs() {
        return new ArrayList<String[]>(notifs);
    }

    public static boolean safe(String p) {
        if (p == null || p.length() == 0) return true;
        String s = p.toLowerCase();
        String[] k = {"com.myai.app", "dialer", "incallui", "telecom", "emergency", "shizuku",
            "com.android.settings", "com.android.phone", "com.android.mms", "com.android.systemui",
            "launcher", "com.miui.home", "com.android.contacts", "com.android.server"};
        for (String x : k) if (s.contains(x)) return true;
        return false;
    }

    public static String label(Context c, String p) {
        if (p == null || p.length() == 0) return "";
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString();
        } catch (Throwable e) {
            return p;
        }
    }
}
