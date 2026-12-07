package com.myai.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class UnlockReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context c, Intent i) {
        final PendingResult pr = goAsync();
        new Thread(new Runnable() {
            public void run() {
                try {
                    SharedPreferences sp = c.getSharedPreferences("mon", 0);
                    long lu = sp.getLong("lockUntil", 0);
                    if (System.currentTimeMillis() >= lu - 1000 && !sp.getString("locked", "[]").equals("[]")) Lk.unlock(sp);
                } catch (Throwable e) {
                }
                pr.finish();
            }
        }).start();
    }
}
