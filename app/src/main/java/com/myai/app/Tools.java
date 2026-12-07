package com.myai.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.util.Calendar;
import java.util.LinkedHashMap;
import org.json.JSONArray;
import org.json.JSONObject;

public class Tools {
    public static final String NOTE = "\n\n【你的工具】你有工具可以用：get_status 查看现在的情况和用户允许你管的应用清单；lock_apps 锁定应用；unlock_apps 解锁；pull_back 把用户叫回聊天。做决定前先调用 get_status。用户问你能做什么、被允许什么时，先调用 get_status 再回答，不要凭感觉说不会。原则：先劝说和警告，用户明显违约又劝不动才锁；锁之前要在消息里说清楚原因；用户认错或答应后可以提前解锁；你只能管用户'不准玩'清单里的应用。";

    static JSONObject fn(String n, String d, JSONObject props) throws Exception {
        JSONObject params = new JSONObject().put("type", "object").put("properties", props == null ? new JSONObject() : props);
        return new JSONObject().put("type", "function").put("function", new JSONObject().put("name", n).put("description", d).put("parameters", params));
    }

    public static String schema() {
        try {
            JSONArray a = new JSONArray();
            a.put(fn("get_status", "查看现在的情况：时间、用户在用哪个应用、用户允许你管的应用清单、锁定状态、警告次数、规则、Shizuku是否可用、最近通知概况。做决定前先调用它。", null));
            JSONObject lp = new JSONObject();
            lp.put("minutes", new JSONObject().put("type", "integer").put("description", "锁定多少分钟，1到120"));
            lp.put("packages", new JSONObject().put("type", "array").put("items", new JSONObject().put("type", "string")).put("description", "要锁的应用包名，不填就是清单里全部"));
            a.put(fn("lock_apps", "把用户允许你管的'不准玩'清单里的应用锁定一段时间，到时间自动解锁。只在用户明显违约、劝说无效时使用。", lp));
            a.put(fn("unlock_apps", "解锁全部被锁的应用，比如用户认错、答应听话之后。", null));
            a.put(fn("pull_back", "把用户叫回和你聊天的界面。", null));
            return a.toString();
        } catch (Exception e) {
            return "[]";
        }
    }

    static boolean has(JSONArray a, String p) {
        if (a == null) return false;
        for (int i = 0; i < a.length(); i++) if (p.equals(a.optString(i))) return true;
        return false;
    }

    static JSONArray targets(JSONObject cfg, JSONArray req) {
        JSONArray target = new JSONArray();
        JSONArray bl = cfg.optJSONArray("block");
        if (bl != null) {
            for (int i = 0; i < bl.length(); i++) {
                String p = bl.optString(i);
                if (Lk.ok(p) && (req == null || req.length() == 0 || has(req, p))) target.put(p);
            }
        }
        return target;
    }

    public static String run(final Context c, String name, String args) {
        try {
            SharedPreferences sp = c.getSharedPreferences("mon", 0);
            JSONObject cfg = new JSONObject(sp.getString("cfg", "{}"));
            JSONObject a = new JSONObject(args == null || args.trim().length() == 0 ? "{}" : args);
            long now = System.currentTimeMillis();
            if (name.startsWith("ui_") && a.optInt("_u", 0) != 1) return "没有这个工具：" + name;

            if ("get_status".equals(name)) return status(c, sp, cfg, now);

            if ("lock_apps".equals(name)) {
                if (!cfg.optBoolean("on", false)) return "失败：用户的监督总开关没开，你不能锁应用。";
                if (!cfg.optBoolean("agent", false)) return "失败：用户没有允许你自己决定锁应用。";
                JSONArray target = targets(cfg, a.optJSONArray("packages"));
                if (target.length() == 0) return "失败：没有可以锁的应用。你只能锁用户'不准玩'清单里的应用，清单为空，或者你指定的不在清单里。";
                if (!Lk.up()) return "失败：Shizuku 没有运行或没授权，现在锁不了。";
                int min = Math.max(1, Math.min(120, a.optInt("minutes", cfg.optInt("lockMin", 30))));
                long until = now + min * 60000L;
                sp.edit().putLong("lockUntil", until).apply();
                Lk.arm(c, until);
                Lk.lock(sp, target);
                return "已锁定" + target.length() + "个应用，" + min + "分钟后自动解锁。";
            }

            if ("unlock_apps".equals(name)) return Lk.unlock(sp);

            if ("pull_back".equals(name)) {
                if (!cfg.optBoolean("on", false)) return "失败：监督总开关没开。";
                Intent i = new Intent(c, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                c.startActivity(i);
                return "已把用户叫回聊天界面（如果手机没给后台弹出权限，可能没成功）。";
            }

            if ("ui_forcelock".equals(name)) {
                if (!cfg.optBoolean("on", false)) return "失败：请先勾选「开启监督」并保存。";
                JSONArray target = targets(cfg, null);
                if (target.length() == 0) return "失败：'不准玩'名单是空的，先选应用并保存。";
                if (!Lk.up()) return "失败：Shizuku 没有运行或没授权，没法锁。";
                int min = Math.max(1, Math.min(240, a.optInt("minutes", cfg.optInt("lockMin", 30))));
                long until = now + min * 60000L;
                sp.edit().putLong("lockUntil", until).apply();
                Lk.arm(c, until);
                Lk.lock(sp, target);
                return "已强制锁定" + target.length() + "个应用" + min + "分钟。想提前解开，点「解锁全部应用」。";
            }

            if ("ui_extra".equals(name)) {
                sp.edit().putString("extra", a.optString("t", "")).apply();
                return "ok";
            }

            if ("ui_pop".equals(name)) {
                final int d = Math.max(0, Math.min(60, a.optInt("sec", 8)));
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    public void run() {
                        Pop.show(c.getApplicationContext(), "测试弹窗", "收到这条，说明不打开软件也能弹出消息。");
                    }
                }, d * 1000L);
                return "已安排，" + d + "秒后弹出。请现在按 Home 键回到桌面等着。没弹出的话，检查悬浮窗权限。";
            }

            return "没有这个工具：" + name;
        } catch (Throwable e) {
            return "工具出错：" + e;
        }
    }

    static String status(Context c, SharedPreferences sp, JSONObject cfg, long now) throws Exception {
        JSONObject o = new JSONObject();
        Calendar cal = Calendar.getInstance();
        o.put("现在时间", cal.get(Calendar.YEAR) + "年" + (cal.get(Calendar.MONTH) + 1) + "月" + cal.get(Calendar.DAY_OF_MONTH) + "日 " + cal.get(Calendar.HOUR_OF_DAY) + ":" + String.format("%02d", cal.get(Calendar.MINUTE)));
        o.put("监督总开关", cfg.optBoolean("on", false) ? "开" : "关");
        o.put("允许你自己决定锁应用", cfg.optBoolean("agent", false) ? "是" : "否");
        o.put("强制模式", cfg.optBoolean("hard", false) ? "开（违约超时系统直接锁）" : "关");
        JSONArray al = new JSONArray();
        JSONArray bl = cfg.optJSONArray("block");
        if (bl != null) {
            for (int i = 0; i < bl.length(); i++) al.put(Mon.label(c, bl.optString(i)) + "（" + bl.optString(i) + "）");
        }
        o.put("用户允许你管的应用清单", al);
        String fg = Mon.fgPkg;
        boolean me = fg == null || fg.length() == 0 || fg.equals(c.getPackageName());
        o.put("用户当前在用的应用", me ? "（正在和你聊天，或在桌面）" : Mon.label(c, fg));
        if (!me && Mon.fgSince > 0) o.put("已经待了多少秒", (now - Mon.fgSince) / 1000);
        long lu = sp.getLong("lockUntil", 0);
        o.put("锁定剩余分钟", lu > now ? (lu - now) / 60000 + 1 : 0);
        JSONArray lk = new JSONArray(sp.getString("locked", "[]"));
        JSONArray lkl = new JSONArray();
        for (int i = 0; i < lk.length(); i++) lkl.put(Mon.label(c, lk.optString(i)));
        o.put("当前被锁的应用", lkl);
        o.put("当前警告次数", sp.getInt("strikes", 0));
        JSONObject rules = new JSONObject();
        rules.put("在清单应用里最多待秒数", cfg.optInt("grace", 20));
        rules.put("累计几次警告自动锁", cfg.optInt("max", 3));
        rules.put("默认锁定分钟", cfg.optInt("lockMin", 30));
        o.put("规则", rules);
        o.put("Shizuku可用", Sh.run("id").startsWith("uid=") ? "是" : "否");
        LinkedHashMap<String, Integer> cnt = new LinkedHashMap<String, Integer>();
        for (String[] n : Mon.getNotifs()) {
            if (now - Long.parseLong(n[3]) > 3600000L) continue;
            Integer k = cnt.get(n[1]);
            cnt.put(n[1], k == null ? 1 : k + 1);
        }
        JSONArray na = new JSONArray();
        for (String k : cnt.keySet()) na.put(k + cnt.get(k) + "条");
        o.put("最近一小时的通知", na);
        return o.toString();
    }
}
