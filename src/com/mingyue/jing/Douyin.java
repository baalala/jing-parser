package com.mingyue.jing;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 抖音：分享页 / 详情接口 / 第三方接口 / 主站 SSR，四条路挨着试。 */
public class Douyin {

    static final Pattern P_ID = Pattern.compile(
            "(?:/video/|/note/|modal_id=|aweme_id=)(\\d{15,25})");
    static final Pattern P_SHORT = Pattern.compile(
            "https?://v\\.douyin\\.com/[A-Za-z0-9_\\-]+");
    static final Pattern P_BARE = Pattern.compile("(?:^|\\D)(\\d{18,20})(?:\\D|$)");

    /** 从一段文本里摸出作品 id；短链会联网展开。 */
    public static String idOf(String text, Log log) throws Exception {
        if (text == null) return null;
        Matcher m = P_ID.matcher(text);
        if (m.find()) return m.group(1);
        Matcher s = P_SHORT.matcher(text);
        if (s.find()) {
            String shortUrl = s.group();
            log.line("展开短链 " + shortUrl);
            String real = Net.follow(shortUrl, Net.UA_IOS);
            log.line("→ " + real);
            Matcher m2 = P_ID.matcher(real);
            if (m2.find()) return m2.group(1);
            Matcher b = P_BARE.matcher(real);
            if (b.find()) return b.group(1);
            return null;
        }
        Matcher b = P_BARE.matcher(text);
        if (b.find()) return b.group(1);
        return null;
    }

    public static boolean looks(String text) {
        if (text == null) return false;
        String t = text.toLowerCase();
        return t.contains("douyin.com") || P_ID.matcher(text).find();
    }

    /* ---------------- 主流程 ---------------- */

    public static Result resolve(String input, Log log) throws Exception {
        Result r = new Result();
        // 只有抖音，platform 不记了
        r.input = input;

        String id = idOf(input, log);
        if (id == null) throw new Exception("没认出抖音的作品 id，把整段分享文本贴进来试试。");
        r.vid = id;
        log.line("作品 id " + id);

        // A 分享页：抖音对同一 IP 刷太快会甩空壳，所以慢慢来、只重试两次
        String[] uas = {Net.UA_IOS, Net.UA_AND};
        for (int i = 0; i < uas.length && r.items.isEmpty(); i++) {
            if (i > 0) ttwidTried = false;
            try {
                String json = shareJson(id, uas[i], log);
                if (json == null) {
                    log.line("分享页没给数据（第 " + (i + 1) + " 次）");
                    if (i + 1 < uas.length) Thread.sleep(2500);
                    continue;
                }
                JSONObject root = new JSONObject(json);
                r.items.clear();
                if (mine(root, r.items, r)) r.via = "分享页";
                else {
                    log.line("分享页里没有作品数据，等一会儿再试");
                    if (i + 1 < uas.length) Thread.sleep(5000);
                }
            } catch (Exception e) {
                log.line("分享页没成：" + brief(e));
            }
        }
        if (!r.items.isEmpty()) return finish(r, log);

        // D 详情接口
        try {
            String url = "https://www.iesdouyin.com/aweme/v1/web/aweme/detail/?aweme_id="
                    + id + "&aid=1128&device_platform=android&version_name=23.5.0";
            String body = Net.get(url, Net.UA_IOS, "https://www.iesdouyin.com/share/video/" + id + "/");
            JSONObject root = new JSONObject(body);
            r.items.clear();
            if (mine(root, r.items, r)) r.via = "详情接口";
        } catch (Exception e) {
            log.line("详情接口没成：" + brief(e));
        }
        if (!r.items.isEmpty()) return finish(r, log);

        // B 第三方
        try {
            String api = "https://www.tikwm.com/api/?url="
                    + URLEncoder.encode("https://www.douyin.com/video/" + id, "UTF-8") + "&hd=1";
            String body = Net.get(api, Net.UA_PC, "https://www.tikwm.com/");
            JSONObject root = new JSONObject(body);
            if (root.optInt("code", -1) != 0) {
                throw new Exception(root.optString("msg", "接口返回错误"));
            }
            JSONObject d = root.optJSONObject("data");
            if (d != null) {
                r.title = d.optString("title", "");
                r.author = d.optString("author", "");
                JSONArray imgs = d.optJSONArray("images");
                if (imgs != null && imgs.length() > 0) {
                    for (int i = 0; i < imgs.length(); i++) {
                        String u = imgs.optString(i, "");
                        if (!u.startsWith("http")) continue;
                        r.items.add(imageItem(r.title, r.vid, i + 1, imgs.length(), u));
                    }
                }
                if (r.items.isEmpty()) {
                    String hd = d.optString("hdplay", "");
                    String sd = d.optString("play", "");
                    List<String> urls = new ArrayList<String>();
                    addUrl(urls, hd);
                    addUrl(urls, sd);
                    if (!urls.isEmpty()) r.items.add(videoItem(r.title, r.vid, urls));
                }
                if (!r.items.isEmpty()) r.via = "第三方接口";
            }
        } catch (Exception e) {
            log.line("第三方接口没成：" + brief(e));
        }
        if (!r.items.isEmpty()) return finish(r, log);

        // C 主站
        try {
            String html = Net.get("https://www.douyin.com/video/" + id, Net.UA_PC,
                    "https://www.douyin.com/");
            List<String> urls = scrapePlay(html);
            if (!urls.isEmpty()) {
                r.items.add(videoItem(r.title, id, urls));
                r.via = "主站页面";
            }
        } catch (Exception e) {
            log.line("主站页面没成：" + brief(e));
        }
        if (!r.items.isEmpty()) return finish(r, log);

        throw new Exception("四条路都没解析出东西，可能被风控了，过一会再试。");
    }

    static Result finish(Result r, Log log) {
        if (Ui.blank(r.title)) r.title = "抖音作品";
        if (Ui.blank(r.vid)) r.vid = "";
        log.line("走 " + r.via + " 解析到 " + r.items.size() + " 项");
        return r;
    }

    /** 兼容模式：优先拿 H.264，音响、老播放器才放得出来。 */
    public static boolean compatH264 = true;

    /* ---------------- 分享页 ---------------- */

    static boolean ttwidTried = false;

    /** 自己给自己发一张 ttwid，分享页才肯给完整数据 */
    static void ensureTtwid(String ua, Log log) {
        if (ttwidTried) return;
        ttwidTried = true;
        try {
            String body = "{\"region\":\"cn\",\"aid\":1768,\"needFid\":false,"
                    + "\"service\":\"www.ixigua.com\",\"migrate_info\":"
                    + "{\"ticket\":\"\",\"source\":\"node\"},"
                    + "\"cbUrlProtocol\":\"https\",\"union\":true}";
            Net.postJson("https://ttwid.bytedance.com/ttwid/union/register/", ua, body);
            String id = Net.getCookie("ttwid.bytedance.com", "ttwid");
            if (id.length() == 0) {
                log.line("ttwid 没拿到");
                return;
            }
            Net.putCookie("www.iesdouyin.com", "ttwid", id);
            Net.putCookie("www.douyin.com", "ttwid", id);
            log.line("拿到 ttwid");
        } catch (Exception e) {
            log.line("ttwid 没拿到：" + brief(e));
        }
    }

    static String shareJson(String id, String ua, Log log) throws Exception {
        ensureTtwid(ua, log);
        String url = "https://www.iesdouyin.com/share/video/" + id + "/";
        String html = Net.get(url, ua, "https://www.iesdouyin.com/");
        int i = html.indexOf("window._ROUTER_DATA");
        if (i < 0) return null;
        int eq = html.indexOf('=', i);
        if (eq < 0) return null;
        int end = html.indexOf("</script>", eq);
        if (end < 0) end = html.length();
        String json = html.substring(eq + 1, end).trim();
        if (json.endsWith(";")) json = json.substring(0, json.length() - 1);
        return json.startsWith("{") ? json : null;
    }

    /* ---------------- 从 JSON 里刨 ---------------- */

    static boolean mine(Object node, List<Item> out, Result r) {
        return walk(node, out, r, 0);
    }

    static boolean walk(Object node, List<Item> out, Result r, int depth) {
        if (depth > 10 || node == null) return false;
        if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
            JSONArray il = o.optJSONArray("item_list");
            if (il != null && il.length() > 0) {
                for (int i = 0; i < il.length(); i++) {
                    JSONObject it = il.optJSONObject(i);
                    if (it != null && fromItem(it, out, r)) return true;
                }
            }
            JSONObject det = o.optJSONObject("aweme_detail");
            if (det != null && fromItem(det, out, r)) return true;
            Iterator<String> keys = o.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                Object v = o.opt(k);
                if (v instanceof JSONObject || v instanceof JSONArray) {
                    if (walk(v, out, r, depth + 1)) return true;
                }
            }
            return false;
        }
        if (node instanceof JSONArray) {
            JSONArray a = (JSONArray) node;
            for (int i = 0; i < a.length(); i++) {
                if (walk(a.opt(i), out, r, depth + 1)) return true;
            }
        }
        return false;
    }

    /** 一条作品：图集优先，其次视频 */
    static boolean fromItem(JSONObject it, List<Item> out, Result r) {
        String desc = it.optString("desc", "");
        String author = "";
        JSONObject au = it.optJSONObject("author");
        if (au != null) author = au.optString("nickname", "");
        String id = it.optString("aweme_id", "");
        if (r != null) {
            if (r.title.length() == 0) r.title = desc;
            if (r.author.length() == 0) r.author = author;
            if (r.vid.length() == 0) r.vid = id;
        }

        JSONArray imgs = it.optJSONArray("images");
        if (imgs != null && imgs.length() > 0) {
            List<Item> tmp = new ArrayList<Item>();
            for (int i = 0; i < imgs.length(); i++) {
                Object one = imgs.opt(i);
                List<String> us = urlsOf(one, "url_list");
                if (us.isEmpty()) us = urlsOf(one, "download_url_list");
                if (us.isEmpty()) continue;
                Item m = imageItem(desc, id, i + 1, imgs.length(), us.get(0));
                for (int k = 1; k < us.size(); k++) m.urls.add(us.get(k));
                tmp.add(m);
            }
            if (!tmp.isEmpty()) {
                out.clear();
                out.addAll(tmp);
                return true;
            }
        }

        JSONObject video = it.optJSONObject("video");
        if (video == null) return false;
        List<String> urls = new ArrayList<String>();

        // 1) 接口明确标着 H.264 的那份，排最前
        JSONObject h264 = video.optJSONObject("play_addr_h264");
        if (h264 != null) {
            JSONArray ul = h264.optJSONArray("url_list");
            if (ul != null) {
                for (int i = 0; i < ul.length(); i++) addUrl(urls, ul.optString(i, ""));
            }
        }
        // 2) bit_rate 里每条都带编码标记，挑不是 h265 的
        JSONArray brs = video.optJSONArray("bit_rate");
        if (brs != null) {
            for (int i = 0; i < brs.length(); i++) {
                JSONObject b = brs.optJSONObject(i);
                if (b == null) continue;
                if (b.optBoolean("is_h265", false) || b.optInt("is_h265", 0) == 1) continue;
                JSONArray ul = b.optJSONArray("url_list");
                if (ul == null) {
                    JSONObject pa = b.optJSONObject("play_addr");
                    if (pa != null) ul = pa.optJSONArray("url_list");
                }
                if (ul != null) {
                    for (int k = 0; k < ul.length(); k++) addUrl(urls, ul.optString(k, ""));
                }
            }
        }
        // 3) 普通 play_addr 兜底（可能是 H.265 原片）
        JSONObject play = video.optJSONObject("play_addr");
        if (play != null) {
            JSONArray ul = play.optJSONArray("url_list");
            if (ul != null) {
                for (int i = 0; i < ul.length(); i++) addUrl(urls, ul.optString(i, ""));
            }
            String uri = play.optString("uri", "");
            if (isVideoUri(uri)) {
                addUrl(urls, "https://www.douyin.com/aweme/v1/play/?video_id=" + uri
                        + "&ratio=1080p&line=0");
                addUrl(urls, "https://aweme.snssdk.com/aweme/v1/play/?video_id=" + uri
                        + "&ratio=1080p&line=0");
            }
        }
        if (urls.isEmpty()) return false;
        out.clear();
        out.add(videoItem(desc, id, urls));
        return true;
    }

    /** 从 {"url_list":[...]} 这种结构里掏链接 */
    static List<String> urlsOf(Object node, String key) {
        List<String> list = new ArrayList<String>();
        if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
            JSONArray a = o.optJSONArray(key);
            if (a != null) {
                for (int i = 0; i < a.length(); i++) addUrl(list, a.optString(i, ""));
            } else if (o.has(key)) {
                addUrl(list, o.optString(key, ""));
            }
        } else if (node instanceof String) {
            addUrl(list, (String) node);
        }
        return list;
    }

    static void addUrl(List<String> list, String u) {
        if (u == null) return;
        u = cleanUrl(u);
        if (u == null) return;
        if (!list.contains(u)) list.add(u);
    }

    /** 把水印版地址掰成无水印版：playwm -> play，顺手拆掉 logo_name */
    static String cleanUrl(String raw) {
        String u = raw.trim().replace("\\u002F", "/").replace("\\/", "/");
        if (u.length() < 12 || !u.startsWith("http")) return null;
        u = u.replace("/playwm/", "/play/")
             .replace("/playwm?", "/play?")
             .replace("/playwm", "/play")
             .replace("watermark=1", "watermark=0")
             .replace("&watermark=1", "")
             .replaceAll("[&?]logo_name=[^&]*", "");
        if (u.endsWith("?") || u.endsWith("&")) u = u.substring(0, u.length() - 1);
        u = u.replace("?&", "?").replace("&&", "&");
        return u;
    }

    /** 是不是像样的 video uri（头像那种 100x100/aweme-avatar 不算） */
    static boolean isVideoUri(String uri) {
        if (uri == null) return false;
        return uri.matches("v[0-9][0-9a-zA-Z]+");
    }

    /* ---------------- 主站兜底 ---------------- */

    static List<String> scrapePlay(String html) {
        List<String> out = new ArrayList<String>();
        if (html == null) return out;
        String h = html.replace("\\u002F", "/").replace("\\/", "/");
        Matcher m = Pattern.compile("https?://[^\"'\\\\<> ]*(?:aweme/v1/play|douyinvod)[^\"'\\\\<> ]*")
                .matcher(h);
        while (m.find() && out.size() < 6) addUrl(out, m.group());
        if (out.isEmpty()) {
            Matcher u = Pattern.compile("\"uri\":\"(v0[0-9a-zA-Z]+)\"").matcher(h);
            if (u.find()) {
                addUrl(out, "https://www.douyin.com/aweme/v1/play/?video_id=" + u.group(1)
                        + "&ratio=1080p&line=0");
            }
        }
        return out;
    }

    /* ---------------- 造条目 ---------------- */

    static Item videoItem(String title, String id, List<String> urls) {
        Item m = new Item();
        m.kind = Item.VIDEO;
        m.ext = "mp4";
        m.note = compatH264 ? "H.264 兼容版" : "无水印";
        m.ua = Net.UA_IOS;
        m.referer = "https://www.douyin.com/";
        String uri = "";
        for (String u : urls) {
            if (u.contains("video_id=")) {
                int p = u.indexOf("video_id=") + 9;
                int e = u.indexOf('&', p);
                uri = e < 0 ? u.substring(p) : u.substring(p, e);
                if (uri.length() > 0) break;
            }
        }
        if (uri.length() > 0) {
            // ratio 决定了抖音给哪个版本：720p 基本都会转成 H.264，1080p 有时直接甩 H.265 原片
            String hd = "https://www.douyin.com/aweme/v1/play/?video_id=" + uri
                    + "&ratio=1080p&line=0";
            String hd2 = "https://aweme.snssdk.com/aweme/v1/play/?video_id=" + uri
                    + "&ratio=1080p&line=0";
            String sd = "https://www.douyin.com/aweme/v1/play/?video_id=" + uri
                    + "&ratio=720p&line=0";
            String sd2 = "https://aweme.snssdk.com/aweme/v1/play/?video_id=" + uri
                    + "&ratio=720p&line=0";
            urls.remove(hd);
            urls.remove(hd2);
            urls.remove(sd);
            urls.remove(sd2);
            if (compatH264) {
                // 先 720p（能出 H.264），接口给的 h264 地址跟着，最后才是 1080p
                urls.add(0, sd);
                urls.add(1, sd2);
                urls.add(hd);
                urls.add(hd2);
            } else {
                urls.add(0, hd);
                urls.add(1, hd2);
                urls.add(sd);
                urls.add(sd2);
            }
        }
        m.urls.addAll(urls);
        m.title = base(title, id);
        return m;
    }

    static Item imageItem(String title, String id, int index, int total, String rawUrl) {
        String url = cleanUrl(rawUrl);
        if (url == null) url = rawUrl;
        Item m = new Item();
        m.kind = Item.IMAGE;
        m.ext = extOf(url);
        m.note = "图 " + index + "/" + total;
        m.ua = Net.UA_AND;
        m.referer = "https://www.douyin.com/";
        m.urls.add(url);
        String b = base(title, id);
        m.title = b + "_" + (index < 10 ? "0" + index : String.valueOf(index));
        return m;
    }

    static String base(String title, String id) {
        // 话题标签写进文件名太长，砍掉
        String raw = title == null ? "" : title;
        int hash = raw.indexOf('#');
        if (hash > 0) raw = raw.substring(0, hash);
        String t = Paths.clean(raw);
        if (t.length() > 48) t = t.substring(0, 48);
        String tail = id == null ? "" : id;
        if (tail.length() > 6) tail = tail.substring(tail.length() - 6);
        if (t.length() == 0) return "抖音_" + (id == null ? "0" : id);
        return tail.length() == 0 ? t : t + "_" + tail;
    }

    static String extOf(String url) {
        String u = url == null ? "" : url;
        int q = u.indexOf('?');
        if (q > 0) u = u.substring(0, q);
        int d = u.lastIndexOf('.');
        if (d < 0 || d < u.length() - 6) return "jpg";
        String e = u.substring(d + 1).toLowerCase();
        if (e.equals("jpeg") || e.equals("jpg") || e.equals("png")
                || e.equals("webp") || e.equals("gif") || e.equals("heic")
                || e.equals("avif")) return e;
        return "jpg";
    }

    static String brief(Exception e) {
        String m = e.getMessage();
        if (m == null) m = e.getClass().getSimpleName();
        return m.length() > 80 ? m.substring(0, 80) : m;
    }

    public interface Log {
        void line(String s);
    }
}
