package com.myai.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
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
import org.json.JSONObject;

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
        w.loadUrl("file:///android_asset/index.html");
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
