package com.mingyue.jing;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;

/** 把视频里的声音拆出来，转成 mp3。 */
public class Audio {

    public interface P {
        void on(int percent);
    }

    static final String MIME = "audio/";

    public static void toMp3(File in, File out, P prog) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(in.getPath());

        int track = -1;
        MediaFormat fmt = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i);
            String m = f.getString(MediaFormat.KEY_MIME);
            if (m != null && m.startsWith(MIME)) {
                track = i;
                fmt = f;
                break;
            }
        }
        if (track < 0 || fmt == null) {
            ex.release();
            throw new Exception("这个视频没有声音");
        }
        ex.selectTrack(track);

        long durationUs = -1;
        try {
            if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                durationUs = fmt.getLong(MediaFormat.KEY_DURATION);
            }
        } catch (Exception ignore) {
        }

        MediaCodec dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
        dec.configure(fmt, null, null, 0);
        dec.start();

        FileOutputStream fos = new FileOutputStream(out);
        BufferedOutputStream bos = new BufferedOutputStream(fos, 65536);
        Mp3Lame enc = null;
        int ch = 2;
        int rate = 44100;
        boolean floatPcm = false;
        MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
        boolean inDone = false;
        boolean outDone = false;
        long lastPts = 0;
        boolean any = false;
        int idle = 0;

        try {
            while (!outDone) {
                boolean didWork = false;
                if (!inDone) {
                    int iIdx = dec.dequeueInputBuffer(10000);
                    if (iIdx >= 0) {
                        ByteBuffer ib = dec.getInputBuffer(iIdx);
                        int sz = ib == null ? -1 : ex.readSampleData(ib, 0);
                        if (sz < 0) {
                            dec.queueInputBuffer(iIdx, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            long pts = ex.getSampleTime();
                            if (pts > 0) lastPts = pts;
                            dec.queueInputBuffer(iIdx, 0, sz, pts, 0);
                            ex.advance();
                            didWork = true;
                        }
                    }
                }

                int oIdx = dec.dequeueOutputBuffer(bi, 10000);
                if (oIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = dec.getOutputFormat();
                    try {
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        }
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        }
                        if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            floatPcm = of.getInteger(MediaFormat.KEY_PCM_ENCODING) == 4;
                        }
                    } catch (Exception ignore) {
                    }
                    if (enc == null) enc = new Mp3Lame(ch, rate, 128, 5);
                } else if (oIdx >= 0) {
                    didWork = true;
                    if (bi.size > 0) {
                        if (enc == null) enc = new Mp3Lame(ch, rate, 128, 5);
                        ByteBuffer ob = dec.getOutputBuffer(oIdx);
                        if (ob != null) {
                            ob.position(bi.offset);
                            ob.limit(bi.offset + bi.size);
                            byte[] raw = new byte[bi.size];
                            ob.get(raw);
                            short[] pcm = floatPcm ? fromFloat(raw) : from16(raw);
                            write(enc, bos, pcm, ch);
                            any = true;
                        }
                    }
                    dec.releaseOutputBuffer(oIdx, false);
                    if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;

                    if (prog != null && durationUs > 0) {
                        int pct = (int) (lastPts * 100 / durationUs);
                        prog.on(Math.max(0, Math.min(99, pct)));
                    }
                }

                if (didWork) {
                    idle = 0;
                } else if (++idle > 600) {
                    throw new Exception("解码卡住了，换个视频试试");
                }
            }

            if (enc == null || !any) throw new Exception("这个视频没有声音");
            byte[] tail = new byte[enc.buffer(1152)];
            int n = enc.flush(tail);
            if (n > 0) bos.write(tail, 0, n);
            bos.flush();
            if (prog != null) prog.on(100);
        } catch (Exception e) {
            try {
                bos.close();
            } catch (Exception ignore) {
            }
            out.delete();
            throw e;
        } finally {
            if (enc != null) enc.close();
            try {
                bos.close();
            } catch (Exception ignore) {
            }
            try {
                dec.stop();
            } catch (Exception ignore) {
            }
            try {
                dec.release();
            } catch (Exception ignore) {
            }
            try {
                ex.release();
            } catch (Exception ignore) {
            }
        }
        if (!out.exists() || out.length() < 1024) {
            out.delete();
            throw new Exception("没转出东西来");
        }
    }

    static short[] from16(byte[] raw) {
        int n = raw.length / 2;
        short[] s = new short[n];
        for (int i = 0; i < n; i++) {
            s[i] = (short) ((raw[i * 2] & 0xff) | (raw[i * 2 + 1] << 8));
        }
        return s;
    }

    static short[] fromFloat(byte[] raw) {
        int n = raw.length / 4;
        short[] s = new short[n];
        for (int i = 0; i < n; i++) {
            int b = ((raw[i * 4] & 0xff)) | ((raw[i * 4 + 1] & 0xff) << 8)
                    | ((raw[i * 4 + 2] & 0xff) << 16) | ((raw[i * 4 + 3] & 0xff) << 24);
            float f = Float.intBitsToFloat(b);
            if (f > 1f) f = 1f;
            if (f < -1f) f = -1f;
            s[i] = (short) (f * 32767f);
        }
        return s;
    }

    /** 按 1152 帧一段喂给编码器，多声道只取前两路 */
    static void write(Mp3Lame enc, BufferedOutputStream os, short[] pcm, int ch) throws Exception {
        int frames = ch <= 0 ? 0 : pcm.length / ch;
        if (frames <= 0) return;
        int step = 1152;
        byte[] buf = new byte[enc.buffer(step)];
        for (int off = 0; off < frames; off += step) {
            int n = Math.min(step, frames - off);
            short[] chunk;
            if (ch == 1 || ch == 2) {
                chunk = new short[n * ch];
                System.arraycopy(pcm, off * ch, chunk, 0, n * ch);
            } else {
                chunk = new short[n * 2];
                for (int i = 0; i < n; i++) {
                    chunk[i * 2] = pcm[(off + i) * ch];
                    chunk[i * 2 + 1] = pcm[(off + i) * ch + 1];
                }
            }
            int w = enc.encode(chunk, n, buf);
            if (w > 0) os.write(buf, 0, w);
        }
    }
}
