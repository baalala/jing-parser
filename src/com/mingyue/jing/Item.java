package com.mingyue.jing;

import java.util.ArrayList;
import java.util.List;

/** 一条待下载的媒体。 */
public class Item {

    public static final int VIDEO = 1;
    public static final int AUDIO = 2;
    public static final int IMAGE = 3;

    public int kind = VIDEO;
    public String title = "";      // 文件名主体，不含扩展名
    public String ext = "mp4";
    public String note = "";       // 界面上那行说明
    public String referer = "https://www.douyin.com/";
    public String ua = Net.UA_AND;
    public List<String> urls = new ArrayList<String>();

    public String saved = "";      // 下好之后的路径
    public boolean failed = false;
    public boolean downloading = false;

    /** 复制一份只留一个地址的，给「换个地址重下」用 */
    public Item one(String url) {
        Item x = new Item();
        x.kind = kind;
        x.title = title;
        x.ext = ext;
        x.note = note;
        x.referer = referer;
        x.ua = ua;
        x.urls.add(url);
        return x;
    }

    public String mime() {
        if ("mp4".equals(ext)) return "video/mp4";
        if ("m4a".equals(ext)) return "audio/mp4";
        if ("flac".equals(ext)) return "audio/flac";
        if ("mp3".equals(ext)) return "audio/mpeg";
        if ("png".equals(ext)) return "image/png";
        if ("webp".equals(ext)) return "image/webp";
        if ("gif".equals(ext)) return "image/gif";
        return "image/jpeg";
    }

    public String kindName() {
        if (kind == AUDIO) return "音频";
        if (kind == IMAGE) return "图片";
        return "视频";
    }
}
