package com.myai.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

public class Bridge2 {
    Context ctx;
    Handler h = new Handler(Looper.getMainLooper());

    public Bridge2(Context c) {
        ctx = c;
    }

    SharedPreferences sp() {
        return ctx.getSharedPreferences("mon", 0);
    }

    @JavascriptInterface
    public String tool(String name, String args) {
        return Tools.run(ctx, name, args);
    }

    @JavascriptInterface
    public String toolsSchema() {
        return Tools.schema();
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

    @JavascriptInterface
    public String diag() {
        try {
            SharedPreferences s = sp();
            JSONObject o = new JSONObject();
            long now = System.currentTimeMillis();
            long lu = s.getLong("lockUntil", 0);
            o.put("running", Mon.running);
            o.put("fg", Mon.fgLabel + " (" + Mon.fgPkg + ")");
            o.put("lockLeft", lu > now ? (lu - now) / 1000 : 0);
            o.put("locked", s.getString("locked", "[]"));
            o.put("strikes", s.getInt("strikes", 0));
            o.put("pend", new JSONArray(s.getString("pend", "[]")).length());
            return o.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    @JavascriptInterface
    public String testLock(String p) {
        if (!Lk.ok(p)) return "这个应用在安全名单里，或者名字不合法，不会被锁：" + p;
        String a = Sh.run("pm suspend --user 0 " + p + " 2>&1").trim();
        String b = Sh.run("dumpsys package " + p + " 2>&1 | grep -i suspended").trim();
        try {
            SharedPreferences s = sp();
            JSONArray arr = new JSONArray(s.getString("locked", "[]"));
            boolean has = false;
            for (int i = 0; i < arr.length(); i++) if (p.equals(arr.optString(i))) has = true;
            if (!has) arr.put(p);
            s.edit().putString("locked", arr.toString()).apply();
        } catch (Throwable e) {
        }
        return "暂停命令输出：" + (a.length() == 0 ? "（没有输出，一般表示成功）" : a) + "\n状态：" + (b.length() == 0 ? "（没查到 suspended 字样）" : b);
    }

    @JavascriptInterface
    public String testUnlock(String p) {
        if (p == null || !p.matches("[A-Za-z0-9._]+")) return "名字不合法";
        String a = Sh.run("pm unsuspend --user 0 " + p + " 2>&1").trim();
        String b = Sh.run("dumpsys package " + p + " 2>&1 | grep -i suspended").trim();
        try {
            SharedPreferences s = sp();
            JSONArray arr = new JSONArray(s.getString("locked", "[]"));
            JSONArray n = new JSONArray();
            for (int i = 0; i < arr.length(); i++) if (!p.equals(arr.optString(i))) n.put(arr.optString(i));
            s.edit().putString("locked", n.toString()).apply();
        } catch (Throwable e) {
        }
        return "恢复命令输出：" + (a.length() == 0 ? "（没有输出，一般表示成功）" : a) + "\n状态：" + (b.length() == 0 ? "（没查到 suspended 字样）" : b);
    }

    @JavascriptInterface
    public String testPull(int sec) {
        final Context ac = ctx.getApplicationContext();
        h.postDelayed(new Runnable() {
            public void run() {
                try {
                    Intent i = new Intent(ac, MainActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    ac.startActivity(i);
                } catch (Throwable e) {
                }
            }
        }, sec * 1000L);
        return "ok";
    }

    @JavascriptInterface
    public String testNotify(int sec) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 24 && !nm.areNotificationsEnabled()) return "通知被系统关闭了，请在系统设置里给本软件打开通知";
            if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) return "没有通知权限";
        } catch (Throwable e) {
        }
        h.postDelayed(new Runnable() {
            public void run() {
                try {
                    NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
                    Notification.Builder b;
                    if (Build.VERSION.SDK_INT >= 26) {
                        nm.createNotificationChannel(new NotificationChannel("msg", "消息", NotificationManager.IMPORTANCE_HIGH));
                        b = new Notification.Builder(ctx, "msg");
                    } else {
                        b = new Notification.Builder(ctx);
                    }
                    Intent i = new Intent(ctx, MainActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    int fl = PendingIntent.FLAG_UPDATE_CURRENT;
                    if (Build.VERSION.SDK_INT >= 23) fl |= PendingIntent.FLAG_IMMUTABLE;
                    PendingIntent pi = PendingIntent.getActivity(ctx, 0, i, fl);
                    b.setContentTitle("测试通知").setContentText("收到这条说明后台通知可用").setSmallIcon(android.R.drawable.ic_dialog_email).setContentIntent(pi).setAutoCancel(true);
                    nm.notify(9001, b.build());
                } catch (Throwable e) {
                }
            }
        }, sec * 1000L);
        return "已安排";
    }

    @JavascriptInterface
    public String testFg(int sec) {
        h.postDelayed(new Runnable() {
            public void run() {
                String s = Mon.running ? ("名称 " + Mon.fgLabel + " ／ 包名 " + Mon.fgPkg) : "监督服务没有运行";
                sp().edit().putString("tfg", s).apply();
            }
        }, sec * 1000L);
        return "ok";
    }

    @JavascriptInterface
    public String tfg() {
        SharedPreferences s = sp();
        String r = s.getString("tfg", "");
        if (r.length() > 0) s.edit().putString("tfg", "").apply();
        return r;
    }

    @JavascriptInterface
    public String testNet() {
        try {
            JSONObject c = new JSONObject(sp().getString("cfg", "{}"));
            String key = c.optString("key", "");
            if (key.length() == 0) return "没有读到 Key（先在设置里填好 Key，点保存）";
            JSONObject body = new JSONObject()
                .put("model", c.optString("model", "deepseek-v4-flash"))
                .put("max_tokens", 5)
                .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", "hi")));
            HttpURLConnection c2 = (HttpURLConnection) new URL("https://api.deepseek.com/chat/completions").openConnection();
            c2.setRequestMethod("POST");
            c2.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c2.setRequestProperty("Authorization", "Bearer " + key.trim());
            c2.setConnectTimeout(15000);
            c2.setReadTimeout(20000);
            c2.setDoOutput(true);
            OutputStream o = c2.getOutputStream();
            o.write(body.toString().getBytes("UTF-8"));
            o.close();
            int code = c2.getResponseCode();
            InputStream in = code >= 400 ? c2.getErrorStream() : c2.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while (in != null && (n = in.read(buf)) > 0) bo.write(buf, 0, n);
            String t = bo.toString("UTF-8");
            if (t.length() > 150) t = t.substring(0, 150);
            return "HTTP " + code + "  " + t;
        } catch (Throwable e) {
            return "出错：" + e;
        }
    }
}
