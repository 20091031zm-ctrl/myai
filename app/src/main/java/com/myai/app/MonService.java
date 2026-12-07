package com.myai.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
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
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;

public class MonService extends Service {
    Handler h = new Handler(Looper.getMainLooper());
    long lastT = 0, lastPull = 0, lastBlockEv = 0, since = 0, lastRetry = 0;
    String cur = "";
    boolean pulled = false;
    int nid = 100;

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
    public void onTaskRemoved(Intent rootIntent) {
        try {
            Intent i = new Intent(getApplicationContext(), MonService.class);
            if (Build.VERSION.SDK_INT >= 26) getApplicationContext().startForegroundService(i);
            else getApplicationContext().startService(i);
        } catch (Throwable e) {
            new Thread(new Runnable() {
                public void run() {
                    Sh.run("am start-foreground-service -n com.myai.app/.MonService");
                }
            }).start();
        }
        super.onTaskRemoved(rootIntent);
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
        b.setContentTitle("TA 在后台陪着你").setContentText("点开可以回到聊天").setSmallIcon(android.R.drawable.ic_dialog_info);
        Notification n = b.build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    static synchronized void savePending(Context c, String text) {
        try {
            SharedPreferences sp = c.getSharedPreferences("mon", 0);
            JSONArray a = new JSONArray(sp.getString("pend", "[]"));
            a.put(new JSONObject().put("t", System.currentTimeMillis()).put("c", text));
            sp.edit().putString("pend", a.toString()).apply();
        } catch (Throwable e) {
        }
    }

    public static synchronized String takePending(Context c) {
        SharedPreferences sp = c.getSharedPreferences("mon", 0);
        String s = sp.getString("pend", "[]");
        if (!s.equals("[]")) sp.edit().putString("pend", "[]").apply();
        return s;
    }

    String post(String key, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.deepseek.com/chat/completions").openConnection();
        c.setRequestMethod("POST");
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("Authorization", "Bearer " + key.trim());
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        c.setDoOutput(true);
        OutputStream o = c.getOutputStream();
        o.write(body.getBytes("UTF-8"));
        o.close();
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while (in != null && (n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toString("UTF-8");
    }

    void notifyMsg(String title, String text) {
        try {
            String[] parts = text.split("\\|\\|\\|");
            String shown = parts.length > 0 ? parts[0].trim() : text;
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel("msg", "消息", NotificationManager.IMPORTANCE_HIGH));
                b = new Notification.Builder(this, "msg");
            } else {
                b = new Notification.Builder(this);
            }
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) fl |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(this, 0, i, fl);
            b.setContentTitle(title).setContentText(shown).setSmallIcon(android.R.drawable.ic_dialog_email).setContentIntent(pi).setAutoCancel(true);
            nm.notify(nid++, b.build());
        } catch (Throwable e) {
        }
    }

    void speak(final String what) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    SharedPreferences sp = getSharedPreferences("mon", 0);
                    JSONObject c = new JSONObject(sp.getString("cfg", "{}"));
                    String key = c.optString("key", "");
                    if (key.length() == 0) return;
                    boolean agent = c.optBoolean("agent", false) && c.optBoolean("on", false);
                    String sys = c.optString("sys", "")
                        + "\n\n【这条是你主动发给用户的消息，不是回复用户。像真人发微信一样，说1到3条简短的话，每条之间只用 ||| 分隔，不要解释这个格式，不要写时间戳。用户已经同意你监督TA，按你的人设自然地说。】"
                        + sp.getString("extra", "")
                        + (agent ? Tools.NOTE : "")
                        + "\n现在的情况：" + what;
                    JSONArray msgs = new JSONArray();
                    msgs.put(new JSONObject().put("role", "system").put("content", sys));
                    JSONArray hist = c.optJSONArray("hist");
                    if (hist != null) {
                        for (int i = 0; i < hist.length(); i++) {
                            JSONObject m = hist.getJSONObject(i);
                            msgs.put(new JSONObject().put("role", m.optString("r")).put("content", m.optString("c")));
                        }
                    }
                    msgs.put(new JSONObject().put("role", "user").put("content", "（系统提示：请按上面的情况，主动给我发消息。）"));
                    JSONArray tools = agent ? new JSONArray(Tools.schema()) : null;
                    String text = "";
                    for (int round = 0; round < 6; round++) {
                        if (round >= 4) tools = null;
                        JSONObject body = new JSONObject().put("model", c.optString("model", "deepseek-v4-flash")).put("messages", msgs);
                        if (tools != null) body.put("tools", tools);
                        JSONObject j = new JSONObject(post(key, body.toString()));
                        if (!j.has("choices")) {
                            if (tools != null) {
                                tools = null;
                                continue;
                            }
                            return;
                        }
                        JSONObject m = j.getJSONArray("choices").getJSONObject(0).getJSONObject("message");
                        JSONArray tc = m.optJSONArray("tool_calls");
                        if (tools != null && tc != null && tc.length() > 0) {
                            JSONObject am = new JSONObject().put("role", "assistant").put("content", m.isNull("content") ? "" : m.optString("content", "")).put("tool_calls", tc);
                            if (m.has("reasoning_content") && !m.isNull("reasoning_content")) am.put("reasoning_content", m.optString("reasoning_content", ""));
                            msgs.put(am);
                            for (int i = 0; i < tc.length(); i++) {
                                JSONObject t = tc.getJSONObject(i);
                                JSONObject f = t.getJSONObject("function");
                                String r = Tools.run(MonService.this, f.optString("name"), f.optString("arguments", "{}"));
                                msgs.put(new JSONObject().put("role", "tool").put("tool_call_id", t.optString("id")).put("content", r));
                            }
                            continue;
                        }
                        text = m.isNull("content") ? "" : m.optString("content", "").trim();
                        break;
                    }
                    if (text.length() == 0) return;
                    savePending(MonService.this, text);
                    String nm = c.optString("name", "TA");
                    notifyMsg(nm, text);
                    if (!getPackageName().equals(cur)) Pop.show(getApplicationContext(), nm, text.replace("|||", "\n"));
                } catch (Throwable e) {
                }
            }
        }).start();
    }

    void unlockAsync() {
        new Thread(new Runnable() {
            public void run() {
                Lk.unlock(getSharedPreferences("mon", 0));
            }
        }).start();
    }

    void pullBack() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
    }

    void step() throws Exception {
        SharedPreferences sp = getSharedPreferences("mon", 0);
        JSONObject c = new JSONObject(sp.getString("cfg", "{}"));
        long now = System.currentTimeMillis();
        boolean on = c.optBoolean("on", false);
        long lockUntil = sp.getLong("lockUntil", 0);

        if (lockUntil > 0 && (now >= lockUntil || !on)) {
            sp.edit().putLong("lockUntil", 0).apply();
            lockUntil = 0;
            unlockAsync();
        } else if (lockUntil == 0 && now - lastRetry > 60000 && !sp.getString("locked", "[]").equals("[]")) {
            lastRetry = now;
            unlockAsync();
        }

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

        if (c.optBoolean("pro", false)) {
            long la = c.optLong("la", 0);
            int proMin = Math.max(5, c.optInt("proMin", 30));
            int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            long proAt = sp.getLong("proAt", 0);
            boolean selfFg = getPackageName().equals(cur);
            if (la > 0 && hr >= 7 && !selfFg && now - la >= proMin * 60000L && proAt < la) {
                sp.edit().putLong("proAt", now).apply();
                speak("用户已经有" + ((now - la) / 60000) + "分钟没理你了，你想主动找TA聊聊天。");
            }
        }

        if (!on) return;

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
        boolean hard = c.optBoolean("hard", false);

        if (now < lockUntil) {
            if (now - lastPull > 3000) {
                lastPull = now;
                pullBack();
                if (now - lastBlockEv > 120000) {
                    lastBlockEv = now;
                    speak("用户在锁定期间又想打开「" + lab + "」，被你拦下来了。");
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
            if (hard) strikes = Math.max(strikes, max);
            SharedPreferences.Editor ed = sp.edit();
            ed.putInt("strikes", strikes).putLong("strikeT", now);
            if (strikes >= max) {
                long until = now + lockMin * 60000L;
                ed.putLong("lockUntil", until).putInt("strikes", 0);
                Lk.arm(this, until);
                final JSONArray blf = bl;
                new Thread(new Runnable() {
                    public void run() {
                        Lk.lock(getSharedPreferences("mon", 0), blf);
                    }
                }).start();
                if (hard) speak("用户开了强制模式，在「" + lab + "」里超过" + grace + "秒，没有再警告，你直接把这些不准玩的应用锁了" + lockMin + "分钟。");
                else speak("用户一直不听话，累计" + strikes + "次警告，你把这些不准玩的应用锁了" + lockMin + "分钟。");
            } else {
                speak("用户在玩被你禁止的「" + lab + "」，已经超过" + grace + "秒，你把用户强制叫回来了，这是第" + strikes + "次警告，累计" + max + "次就会锁定。你可以先查看情况，再决定是只劝说，还是现在就锁。");
            }
            ed.apply();
            pullBack();
        }
    }
}
