package com.mingyue.jing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 直接连上游，没有代理那一套。 */
public class Net {

    public static final String UA_IOS = "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) "
            + "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1";
    public static final String UA_AND = "Mozilla/5.0 (Linux; Android 13; SM-S9180) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
    public static final String UA_PC = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

    /** 简易 cookie 罐：同域自动带上，抖音那套很吃这个 */
    static final Map<String, Map<String, String>> JAR = new HashMap<String, Map<String, String>>();

    public static String cookieOf(String host) {
        synchronized (JAR) {
            Map<String, String> m = JAR.get(host);
            if (m == null || m.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> e : m.entrySet()) {
                if (sb.length() > 0) sb.append("; ");
                sb.append(e.getKey()).append('=').append(e.getValue());
            }
            return sb.toString();
        }
    }

    public static void putCookie(String host, String name, String val) {
        synchronized (JAR) {
            Map<String, String> m = JAR.get(host);
            if (m == null) {
                m = new HashMap<String, String>();
                JAR.put(host, m);
            }
            m.put(name, val);
        }
    }

    public static String getCookie(String host, String name) {
        synchronized (JAR) {
            Map<String, String> m = JAR.get(host);
            return m == null ? "" : (m.containsKey(name) ? m.get(name) : "");
        }
    }

    static void eatCookies(String host, HttpURLConnection c) {
        try {
            for (Map.Entry<String, List<String>> e : c.getHeaderFields().entrySet()) {
                String k = e.getKey();
                if (k == null || !k.equalsIgnoreCase("Set-Cookie")) continue;
                for (String line : e.getValue()) {
                    if (line == null) continue;
                    int eq = line.indexOf('=');
                    if (eq <= 0) continue;
                    String name = line.substring(0, eq).trim();
                    int end = line.indexOf(';', eq);
                    String val = (end > 0 ? line.substring(eq + 1, end) : line.substring(eq + 1)).trim();
                    if (name.length() == 0 || val.length() == 0) continue;
                    synchronized (JAR) {
                        Map<String, String> m = JAR.get(host);
                        if (m == null) {
                            m = new HashMap<String, String>();
                            JAR.put(host, m);
                        }
                        m.put(name, val);
                    }
                }
            }
        } catch (Exception ignore) {
        }
    }

    public interface Progress {
        void on(long got, long total);
    }

    static HttpURLConnection open(String url, String ua, String referer,
                                  int timeout, Map<String, String> extra) throws IOException {
        String cur = url;
        for (int hop = 0; hop < 8; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(timeout);
            c.setReadTimeout(timeout);
            c.setRequestProperty("User-Agent", ua == null ? UA_PC : ua);
            if (referer != null) c.setRequestProperty("Referer", referer);
            c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
            c.setRequestProperty("Accept",
                    "text/html,application/xhtml+xml,application/xml;q=0.9,"
                            + "image/avif,image/webp,*/*;q=0.8");
            boolean hasCookie = false;
            if (extra != null) {
                for (Map.Entry<String, String> e : extra.entrySet()) {
                    if ("Cookie".equalsIgnoreCase(e.getKey())) hasCookie = true;
                    c.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            if (!hasCookie) {
                String ck = cookieOf(new URL(cur).getHost());
                if (ck.length() > 0) c.setRequestProperty("Cookie", ck);
            }
            int code = c.getResponseCode();
            eatCookies(new URL(cur).getHost(), c);
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new IOException("跳转没给地址");
                if (loc.startsWith("/")) {
                    URL u = new URL(cur);
                    loc = u.getProtocol() + "://" + u.getHost()
                            + (u.getPort() > 0 ? ":" + u.getPort() : "") + loc;
                }
                cur = loc;
                continue;
            }
            if (code >= 400) {
                c.disconnect();
                throw new IOException("HTTP " + code);
            }
            return c;
        }
        throw new IOException("跳转次数太多");
    }

    /** 跟随跳转，只拿最终地址 */
    public static String follow(String url, String ua) throws IOException {
        HttpURLConnection c = open(url, ua, null, 15000, null);
        String real = c.getURL().toString();
        c.disconnect();
        return real;
    }

    /** 发个 JSON 过去，顺手把 Set-Cookie 收进罐里 */
    public static String postJson(String url, String ua, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("User-Agent", ua == null ? UA_PC : ua);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Accept", "application/json, text/plain, */*");
        OutputStream os = c.getOutputStream();
        os.write(body.getBytes("UTF-8"));
        os.flush();
        os.close();
        eatCookies(new URL(url).getHost(), c);
        InputStream in = null;
        try {
            in = c.getInputStream();
            return readAll(in);
        } finally {
            close(in);
            c.disconnect();
        }
    }

    public static String get(String url, String ua, String referer) throws IOException {
        return get(url, ua, referer, null);
    }

    public static String get(String url, String ua, String referer, Map<String, String> extra)
            throws IOException {
        HttpURLConnection c = open(url, ua, referer, 20000, extra);
        InputStream in = null;
        try {
            in = c.getInputStream();
            return readAll(in);
        } finally {
            close(in);
            c.disconnect();
        }
    }

    public static Map<String, String> hdr(String k, String v) {
        Map<String, String> m = new HashMap<>();
        m.put(k, v);
        return m;
    }

    public static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return new String(bo.toByteArray(), "UTF-8");
    }

    /** 把 url 的内容写进 out，返回字节数 */
    public static long download(String url, OutputStream out, String ua, String referer,
                                Progress cb) throws IOException {
        HttpURLConnection c = open(url, ua, referer, 25000, null);
        InputStream in = null;
        try {
            in = c.getInputStream();
            long total = c.getContentLength();
            if (total <= 0) total = -1;
            byte[] buf = new byte[32768];
            long got = 0;
            int n;
            int tick = 0;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                got += n;
                if (cb != null && (++tick % 8 == 0 || got == total)) cb.on(got, total);
            }
            out.flush();
            if (cb != null) cb.on(got, total);
            if (got < 1024) throw new IOException("只收到 " + got + " 字节");
            return got;
        } finally {
            close(in);
            c.disconnect();
        }
    }

    static void close(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (Exception ignore) {
            }
        }
    }
}
