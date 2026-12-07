package com.mingyue.jing;

import javax.sound.sampled.AudioFormat;

import de.sciss.jump3r.lowlevel.LameEncoder;

/**
 * 纯 Java 的 LAME（jump3r），PCM 进去 MP3 出来。
 * 别自己接 Lame/LameGlobalFlags 那一套——这么做出来的流是坏的，解出来一片静音；
 * 直接用库自带的 LameEncoder 才正常。为了它，补了个 javax.sound.sampled 的最小壳。
 */
public class Mp3Lame {

    final LameEncoder enc;
    final int channels;
    byte[] pcm;
    byte[] out;

    public Mp3Lame(int channels, int sampleRate, int kbps, int quality) {
        this.channels = channels <= 1 ? 1 : 2;
        AudioFormat src = new AudioFormat(sampleRate, 16, this.channels, true, false);
        enc = new LameEncoder(src, kbps,
                this.channels == 1 ? LameEncoder.CHANNEL_MODE_MONO
                        : LameEncoder.CHANNEL_MODE_JOINT_STEREO,
                quality, false);
    }

    public int buffer(int frames) {
        int n = enc.getMP3BufferSize();
        return n < 8192 ? 8192 : n;
    }

    /** interleaved PCM16（左在前），frames = 每声道样本数 */
    public int encode(short[] pcm, int frames, byte[] dst) throws Exception {
        int need = frames * channels * 2;
        if (this.pcm == null || this.pcm.length < need) this.pcm = new byte[need];
        byte[] b = this.pcm;
        for (int i = 0; i < frames * channels; i++) {
            short v = pcm[i];
            b[i * 2] = (byte) (v & 0xff);
            b[i * 2 + 1] = (byte) ((v >> 8) & 0xff);
        }
        this.out = dst;
        return enc.encodeBuffer(b, 0, need, dst);
    }

    public int flush(byte[] dst) {
        try {
            return enc.encodeFinish(dst);
        } catch (Throwable t) {
            return 0;
        }
    }

    public void close() {
        try {
            enc.close();
        } catch (Throwable ignore) {
        }
    }
}
