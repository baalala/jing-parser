package com.mingyue.jing;

import android.content.Context;
import android.content.SharedPreferences;

/** 就存两样东西：抖音 cookie、上次输入。 */
public class Prefs {

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("jing", Context.MODE_PRIVATE);
    }

    public static String dyCookie(Context c) {
        return sp(c).getString("dy_cookie", "");
    }

    public static void setDyCookie(Context c, String v) {
        sp(c).edit().putString("dy_cookie", v == null ? "" : v).apply();
    }

    /** 兼容模式：视频优先存 H.264（音响、老设备才放得出来）。默认开。 */
    public static boolean compatH264(Context c) {
        return sp(c).getBoolean("h264", true);
    }

    public static void setCompatH264(Context c, boolean v) {
        sp(c).edit().putBoolean("h264", v).apply();
    }

    /** 把一段 cookie 文本拆开，灌进 cookie 罐 */
    public static void applyCookie(String raw) {
        if (raw == null) return;
        String s = raw.trim();
        if (s.startsWith("COOKIE=")) s = s.substring(7);
        s = s.replace("\r", " ").replace("\n", ";");
        for (String part : s.split(";")) {
            String kv = part.trim();
            int eq = kv.indexOf('=');
            if (eq <= 0) continue;
            String k = kv.substring(0, eq).trim();
            String v = kv.substring(eq + 1).trim();
            if (k.length() == 0 || v.length() == 0) continue;
            Net.putCookie("www.iesdouyin.com", k, v);
            Net.putCookie("www.douyin.com", k, v);
        }
    }
}
