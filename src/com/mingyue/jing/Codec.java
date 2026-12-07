package com.mingyue.jing;

import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;

/** 看一个视频文件到底是什么编码，好决定要不要换个地址重下。 */
public class Codec {

    public static final String AVC = "video/avc";   // H.264
    public static final String HEVC = "video/hevc"; // H.265

    /** 第一路视频的 mime，读不出来返回空串。 */
    public static String videoMime(File f) {
        if (f == null || !f.exists()) return "";
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(f.getPath());
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat fmt = ex.getTrackFormat(i);
                String m = fmt.getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("video/")) return m;
            }
        } catch (Throwable ignore) {
        } finally {
            try {
                ex.release();
            } catch (Throwable ignore) {
            }
        }
        return "";
    }

    /** 是不是音响能放的那种（H.264）。读不出来就当不是，宁可多下一次。 */
    public static boolean isH264(File f) {
        return AVC.equals(videoMime(f));
    }
}
