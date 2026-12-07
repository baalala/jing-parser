package com.mingyue.jing;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/** 一律存到系统「下载」目录的根上。 */
public class Saver {

    static final Uri DL = Uri.parse("content://media/external/downloads");

    public static String display(String fileName) {
        return "下载/" + fileName;
    }

    static String mimeOf(String ext) {
        if ("mp3".equals(ext)) return "audio/mpeg";
        if ("m4a".equals(ext)) return "audio/mp4";
        return "video/mp4";
    }

    /* ---------------- 从网址直接下 ---------------- */

    public static String saveUrl(Context c, String name, String ext, Item item, Net.Progress cb)
            throws Exception {
        String full = name + "." + ext;
        if (Build.VERSION.SDK_INT >= 29) return saveModern(c, full, mimeOf(ext), item, cb);
        return saveLegacyUrl(c, full, item, cb);
    }

    /* ---------------- 从本地文件搬 ---------------- */

    public static String saveFile(Context c, String name, String ext, File src) throws Exception {
        String full = name + "." + ext;
        if (Build.VERSION.SDK_INT >= 29) return saveModernFile(c, full, mimeOf(ext), src);
        return saveLegacyFile(c, full, src);
    }

    /** 先落到缓存目录，转格式用 */
    public static File downloadTemp(Item item, File dst, Net.Progress cb) throws Exception {
        FileOutputStream fos = new FileOutputStream(dst);
        try {
            long got = fetch(item, fos, cb);
            if (got <= 0) throw new Exception("没下到东西");
        } catch (Exception e) {
            try {
                fos.close();
            } catch (Exception ignore) {
            }
            dst.delete();
            throw e;
        }
        fos.close();
        if (!dst.exists() || dst.length() < 1024) {
            dst.delete();
            throw new Exception("视频只收到一点点，网络不太行");
        }
        return dst;
    }

    /* ---------------- 实现 ---------------- */

    static class NoSpace extends Exception {
        NoSpace(String m) {
            super(m);
        }
    }

    static Uri insertModern(Context c, String full, String mime) throws Exception {
        ContentResolver cr = c.getContentResolver();
        String rel = Environment.DIRECTORY_DOWNLOADS + "/";
        try {
            cr.delete(DL, MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                    + MediaStore.MediaColumns.RELATIVE_PATH + "=?", new String[]{full, rel});
        } catch (Exception ignore) {
        }
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.MediaColumns.DISPLAY_NAME, full);
        cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        cv.put(MediaStore.MediaColumns.RELATIVE_PATH, rel);
        cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = cr.insert(DL, cv);
        if (uri == null) throw new Exception("写不进下载目录");
        return uri;
    }

    static String saveModern(Context c, String full, String mime, Item item, Net.Progress cb)
            throws Exception {
        ContentResolver cr = c.getContentResolver();
        Uri uri = insertModern(c, full, mime);
        boolean ok = false;
        try {
            OutputStream os = cr.openOutputStream(uri);
            if (os == null) throw new Exception("拿不到写入流");
            try {
                long got = fetch(item, os, cb);
                if (got <= 0) throw new Exception("没下到东西");
            } finally {
                try {
                    os.close();
                } catch (Exception ignore) {
                }
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, done, null, null);
            ok = true;
        } finally {
            if (!ok) {
                try {
                    cr.delete(uri, null, null);
                } catch (Exception ignore) {
                }
            }
        }
        return display(full);
    }

    static String saveModernFile(Context c, String full, String mime, File src) throws Exception {
        ContentResolver cr = c.getContentResolver();
        Uri uri = insertModern(c, full, mime);
        boolean ok = false;
        try {
            OutputStream os = cr.openOutputStream(uri);
            if (os == null) throw new Exception("拿不到写入流");
            InputStream in = new FileInputStream(src);
            try {
                byte[] buf = new byte[32768];
                int n;
                long got = 0;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    got += n;
                }
                if (got <= 0) throw new Exception("文件是空的");
            } finally {
                try {
                    in.close();
                } catch (Exception ignore) {
                }
                try {
                    os.close();
                } catch (Exception ignore) {
                }
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, done, null, null);
            ok = true;
        } finally {
            if (!ok) {
                try {
                    cr.delete(uri, null, null);
                } catch (Exception ignore) {
                }
            }
        }
        return display(full);
    }

    static File downloadDir() {
        return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
    }

    static String saveLegacyUrl(Context c, String full, Item item, Net.Progress cb) throws Exception {
        File dir = downloadDir();
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, full);
        FileOutputStream fos = new FileOutputStream(f);
        try {
            long got = fetch(item, fos, cb);
            if (got <= 0) throw new Exception("没下到东西");
        } catch (Exception e) {
            try {
                fos.close();
            } catch (Exception ignore) {
            }
            f.delete();
            throw e;
        }
        fos.close();
        return display(full);
    }

    static String saveLegacyFile(Context c, String full, File src) throws Exception {
        File dir = downloadDir();
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, full);
        InputStream in = new FileInputStream(src);
        FileOutputStream os = new FileOutputStream(f);
        try {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            os.flush();
        } finally {
            try {
                in.close();
            } catch (Exception ignore) {
            }
            try {
                os.close();
            } catch (Exception ignore) {
            }
        }
        if (f.length() <= 0) {
            f.delete();
            throw new Exception("文件是空的");
        }
        return display(full);
    }

    /** 几个候选地址挨个试 */
    static long fetch(Item item, OutputStream os, Net.Progress cb) throws Exception {
        List<String> urls = item.urls;
        Exception last = null;
        for (String u : urls) {
            if (u == null || u.length() < 10) continue;
            try {
                return Net.download(u, os, item.ua, item.referer, cb);
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new Exception("没有可用的下载地址");
    }

    /**
     * 存视频：优先拿 H.264 的那份（音响、老播放器才放得出来）。
     * 一个地址下完先验编码，不是 H.264 就换个地址再下；实在都没有，就存最后下成功的那个。
     * gotH264[0] 回传：最后存下来的是不是 H.264。
     */
    public static String saveVideoCompat(Context c, String name, Item item, boolean[] gotH264,
                                         Net.Progress cb) throws Exception {
        File dir = c.getCacheDir();
        File firstOk = null;
        Exception last = null;
        String lastMime = "";
        for (String u : item.urls) {
            if (u == null || u.length() < 10) continue;
            File dst = new File(dir, "probe_" + System.nanoTime() + ".mp4");
            try {
                downloadTemp(item.one(u), dst, cb);
                lastMime = Codec.videoMime(dst);
                if (Codec.AVC.equals(lastMime)) {
                    gotH264[0] = true;
                    String p = saveFile(c, name, "mp4", dst);
                    if (firstOk != null) firstOk.delete();
                    dst.delete();
                    return p;
                }
                if (firstOk == null) firstOk = dst;
                else dst.delete();
            } catch (Exception e) {
                last = e;
                dst.delete();
            }
        }
        if (firstOk != null) {
            gotH264[0] = false;
            String p = saveFile(c, name, "mp4", firstOk);
            firstOk.delete();
            return p;
        }
        if (last != null) throw last;
        throw new Exception("没有可用的下载地址");
    }
}
