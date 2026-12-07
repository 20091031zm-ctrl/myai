package com.myai.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import org.json.JSONObject;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        try {
            SharedPreferences sp = c.getSharedPreferences("mon", 0);
            JSONObject cfg = new JSONObject(sp.getString("cfg", "{}"));
            if (cfg.optBoolean("on", false) || cfg.optBoolean("pro", false)) {
                Intent s = new Intent(c, MonService.class);
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s);
                else c.startService(s);
            }
        } catch (Throwable e) {
        }
    }
}
