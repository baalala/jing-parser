package com.mingyue.jing;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 文件名：从分享链接里截一段干净的。 */
public class Paths {

    static final Pattern P_SHORT = Pattern.compile(
            "v\\.douyin\\.com/([A-Za-z0-9_\\-]{4,32})");
    static final Pattern P_ID = Pattern.compile(
            "(?:/video/|/note/|modal_id=|aweme_id=)(\\d{15,25})");

    /** 分享链接里的那串码，比如 https://v.douyin.com/iRAbCd12/ → iRAbCd12 */
    public static String shareCode(String text) {
        if (text == null) return "";
        Matcher m = P_SHORT.matcher(text);
        if (m.find()) return m.group(1);
        return "";
    }

    /** 实在没有短链，就拿作品号的后几位 */
    public static String idTail(String text) {
        if (text == null) return "";
        Matcher m = P_ID.matcher(text);
        if (!m.find()) return "";
        String id = m.group(1);
        return id.length() > 10 ? id.substring(id.length() - 10) : id;
    }

    /** 只留字母数字和横杠，别的都别进文件名 */
    public static String clean(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length() && sb.length() < 48; i++) {
            char ch = s.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
                    || (ch >= '0' && ch <= '9') || ch == '-' || ch == '_') {
                sb.append(ch);
            } else if (ch == ' ' || ch == '\t') {
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '_') sb.append('_');
            }
        }
        String r = sb.toString();
        while (r.length() > 0 && (r.charAt(0) == '_' || r.charAt(0) == '-')) r = r.substring(1);
        while (r.length() > 0 && (r.charAt(r.length() - 1) == '_' || r.charAt(r.length() - 1) == '-')) {
            r = r.substring(0, r.length() - 1);
        }
        return r;
    }

    /** 最终文件名主体（不含扩展名） */
    public static String stem(String shareText, String vid) {
        String code = clean(shareCode(shareText));
        if (code.length() >= 4) return code;
        String tail = clean(idTail(shareText));
        if (tail.length() >= 4) return tail;
        tail = clean(vid);
        if (tail.length() >= 4) return tail.substring(Math.max(0, tail.length() - 10));
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(new Date());
        return "jing_" + stamp;
    }
}
