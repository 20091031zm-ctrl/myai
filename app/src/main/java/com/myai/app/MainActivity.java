package com.myai.app;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    WebView w;
    ValueCallback<Uri[]> fileCb;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        w = new WebView(this);
        setContentView(w);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        w.setWebViewClient(new WebViewClient());
        w.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                try {
                    startActivityForResult(Intent.createChooser(i, "选择图片"), 1);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }
        });
        w.addJavascriptInterface(new Bridge(), "Android");
        w.addJavascriptInterface(new Bridge2(this), "Android2");
        w.loadUrl("file:///android_asset/index.html");
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && fileCb != null) {
            Uri[] r = null;
            if (res == RESULT_OK && data != null && data.getData() != null) {
                r = new Uri[]{data.getData()};
            }
            fileCb.onReceiveValue(r);
            fileCb = null;
        } else {
            super.onActivityResult(req, res, data);
        }
    }

    String post(String url, String auth, String body, int readMs) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Authorization", "Bearer " + auth.trim());
            c.setConnectTimeout(20000);
            c.setReadTimeout(readMs);
            c.setDoOutput(true);
            OutputStream o = c.getOutputStream();
            o.write(body.getBytes("UTF-8"));
            o.close();
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            return read(in);
        } catch (Exception e) {
            try {
                return new JSONObject().put("error", String.valueOf(e)).toString();
            } catch (Exception x) {
                return "{}";
            }
        }
    }

    class Bridge {
        @JavascriptInterface
        public void send(final String id, final String body, final String key) {
            new Thread(new Runnable() {
                public void run() {
                    final String res = post("https://api.deepseek.com/chat/completions", key, body, 90000);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            w.evaluateJavascript("onReply(" + JSONObject.quote(id) + "," + JSONObject.quote(res) + ")", null);
                        }
                    });
                }
            }).start();
        }

        @JavascriptInterface
        public void operit(final String id, final String token, final String task) {
            new Thread(new Runnable() {
                public void run() {
                    String body;
                    try {
                        body = new JSONObject()
                            .put("message", task)
                            .put("response_mode", "sync")
                            .put("show_floating", true)
                            .put("initial_mode", "WINDOW")
                            .put("return_tool_status", false)
                            .toString();
                    } catch (Exception e) {
                        body = "{}";
                    }
                    final String res = post("http://127.0.0.1:8094/api/external-chat", token, body, 180000);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            w.evaluateJavascript("onOperit(" + JSONObject.quote(id) + "," + JSONObject.quote(res) + ")", null);
                        }
                    });
                }
            }).start();
        }

        @JavascriptInterface
        public String monInfo() {
            try {
                JSONObject o = new JSONObject();
                int sh = 0;
                try {
                    if (Shizuku.pingBinder()) {
                        sh = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ? 2 : 1;
                    }
                } catch (Throwable t) {
                    sh = 0;
                }
                AppOpsManager ao = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
                int mode = ao.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), getPackageName());
                boolean us = mode == AppOpsManager.MODE_ALLOWED
                    || (mode == AppOpsManager.MODE_DEFAULT && checkSelfPermission("android.permission.PACKAGE_USAGE_STATS") == PackageManager.PERMISSION_GRANTED);
                String en = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
                boolean nl = en != null && en.contains(getPackageName());
                o.put("shizuku", sh);
                o.put("usage", us);
                o.put("overlay", Settings.canDrawOverlays(MainActivity.this));
                o.put("notif", nl);
                o.put("running", Mon.running);
                return o.toString();
            } catch (Throwable t) {
                return "{}";
            }
        }

        @JavascriptInterface
        public String monGrant() {
            try {
                if (!Shizuku.pingBinder()) return "Shizuku 没有运行，请先打开 Shizuku 应用并启动它";
                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    Shizuku.requestPermission(100);
                    return "请在弹出的窗口里点允许，然后再点一次这个按钮";
                }
                final String p = getPackageName();
                new Thread(new Runnable() {
                    public void run() {
                        String[] cs = {
                            "appops set " + p + " GET_USAGE_STATS allow",
                            "appops set " + p + " SYSTEM_ALERT_WINDOW allow",
                            "cmd notification allow_listener " + p + "/" + p + ".NotifService",
                            "pm grant " + p + " android.permission.POST_NOTIFICATIONS",
                            "dumpsys deviceidle whitelist +" + p
                        };
                        for (String c : cs) Sh.run(c);
                    }
                }).start();
                return "已发出授权命令，几秒后会刷新状态";
            } catch (Throwable t) {
                return "出错：" + t;
            }
        }

        @JavascriptInterface
        public void monOpen(final String what) {
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        Intent i;
                        if ("usage".equals(what)) {
                            i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
                        } else if ("overlay".equals(what)) {
                            i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
                        } else {
                            i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
                        }
                        startActivity(i);
                    } catch (Throwable t) {
                    }
                }
            });
        }

        @JavascriptInterface
        public String monApps() {
            try {
                Intent q = new Intent(Intent.ACTION_MAIN);
                q.addCategory(Intent.CATEGORY_LAUNCHER);
                PackageManager pm = getPackageManager();
                List<ResolveInfo> l = pm.queryIntentActivities(q, 0);
                ArrayList<String[]> a = new ArrayList<String[]>();
                for (ResolveInfo r : l) {
                    String p = r.activityInfo.packageName;
                    if (Mon.safe(p)) continue;
                    boolean dup = false;
                    for (String[] x : a) if (x[0].equals(p)) dup = true;
                    if (!dup) a.add(new String[]{p, r.loadLabel(pm).toString()});
                }
                Collections.sort(a, new Comparator<String[]>() {
                    public int compare(String[] x, String[] y) {
                        return x[1].compareToIgnoreCase(y[1]);
                    }
                });
                JSONArray arr = new JSONArray();
                for (String[] x : a) arr.put(new JSONObject().put("p", x[0]).put("l", x[1]));
                return arr.toString();
            } catch (Throwable t) {
                return "[]";
            }
        }

        @JavascriptInterface
        public void monSet(String json) {
            getSharedPreferences("mon", 0).edit().putString("cfg", json).apply();
        }

        @JavascriptInterface
        public void monStart() {
            try {
                Intent i = new Intent(MainActivity.this, MonService.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
                else startService(i);
            } catch (Throwable t) {
            }
        }

        @JavascriptInterface
        public void monStop() {
            try {
                stopService(new Intent(MainActivity.this, MonService.class));
            } catch (Throwable t) {
            }
        }

        @JavascriptInterface
        public String monEvents() {
            JSONArray a = new JSONArray();
            String s;
            while ((s = Mon.events.poll()) != null) {
                try {
                    a.put(new JSONObject(s));
                } catch (Exception e) {
                }
            }
            return a.toString();
        }

        @JavascriptInterface
        public String monState() {
            try {
                SharedPreferences sp = getSharedPreferences("mon", 0);
                JSONObject c = new JSONObject(sp.getString("cfg", "{}"));
                JSONObject o = new JSONObject();
                long now = System.currentTimeMillis();
                boolean self = getPackageName().equals(Mon.fgPkg);
                o.put("fg", self ? "" : Mon.fgLabel);
                o.put("sec", (Mon.fgSince > 0 && !self) ? (now - Mon.fgSince) / 1000 : 0);
                long lu = sp.getLong("lockUntil", 0);
                o.put("lock", lu > now ? (lu - now) / 60000 + 1 : 0);
                boolean share = c.optBoolean("share", false);
                LinkedHashMap<String, Integer> cnt = new LinkedHashMap<String, Integer>();
                HashMap<String, String> txt = new HashMap<String, String>();
                for (String[] n : Mon.getNotifs()) {
                    if (now - Long.parseLong(n[3]) > 3600000L) continue;
                    Integer k = cnt.get(n[1]);
                    cnt.put(n[1], k == null ? 1 : k + 1);
                    txt.put(n[1], n[2]);
                }
                JSONArray na = new JSONArray();
                for (String k : cnt.keySet()) {
                    JSONObject x = new JSONObject();
                    x.put("l", k);
                    x.put("c", cnt.get(k));
                    if (share) x.put("t", txt.get(k));
                    na.put(x);
                }
                o.put("notifs", na);
                return o.toString();
            } catch (Throwable t) {
                return "{}";
            }
        }
    }

    static String read(InputStream in) throws IOException {
        if (in == null) return "{}";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toString("UTF-8");
    }
}
