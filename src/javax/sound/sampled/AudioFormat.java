package javax.sound.sampled;

import java.util.HashMap;
import java.util.Map;

/**
 * 安卓上没有 javax.sound.sampled，这里补一个最小的。
 * 只实现 jump3r 的 LameEncoder 用到的那几个方法，别当正经音频库用。
 */
public class AudioFormat {

    public static class Encoding {
        public static final Encoding PCM_SIGNED = new Encoding("PCM_SIGNED");
        public static final Encoding PCM_UNSIGNED = new Encoding("PCM_UNSIGNED");
        public static final Encoding PCM_FLOAT = new Encoding("PCM_FLOAT");

        private final String name;

        public Encoding(String name) {
            this.name = name;
        }

        public final String toString() {
            return name;
        }

        public final boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Encoding)) return false;
            return name.equals(((Encoding) o).name);
        }

        public final int hashCode() {
            return name.hashCode();
        }
    }

    protected Encoding encoding;
    protected float sampleRate;
    protected int sampleSizeInBits;
    protected int channels;
    protected int frameSize;
    protected float frameRate;
    protected boolean bigEndian;
    public Map<String, Object> properties;

    public AudioFormat(float sampleRate, int sampleSizeInBits, int channels,
                       boolean signed, boolean bigEndian) {
        this(signed ? Encoding.PCM_SIGNED : Encoding.PCM_UNSIGNED,
                sampleRate, sampleSizeInBits, channels,
                (sampleSizeInBits + 7) / 8 * channels,
                sampleRate, bigEndian, null);
    }

    public AudioFormat(Encoding encoding, float sampleRate, int sampleSizeInBits,
                       int channels, int frameSize, float frameRate, boolean bigEndian) {
        this(encoding, sampleRate, sampleSizeInBits, channels, frameSize, frameRate, bigEndian, null);
    }

    public AudioFormat(Encoding encoding, float sampleRate, int sampleSizeInBits,
                       int channels, int frameSize, float frameRate, boolean bigEndian,
                       Map<String, Object> properties) {
        this.encoding = encoding;
        this.sampleRate = sampleRate;
        this.sampleSizeInBits = sampleSizeInBits;
        this.channels = channels;
        this.frameSize = frameSize;
        this.frameRate = frameRate;
        this.bigEndian = bigEndian;
        this.properties = properties == null ? new HashMap<String, Object>() : properties;
    }

    public Encoding getEncoding() {
        return encoding;
    }

    public float getSampleRate() {
        return sampleRate;
    }

    public int getSampleSizeInBits() {
        return sampleSizeInBits;
    }

    public int getChannels() {
        return channels;
    }

    public int getFrameSize() {
        return frameSize;
    }

    public float getFrameRate() {
        return frameRate;
    }

    public boolean isBigEndian() {
        return bigEndian;
    }

    public String toString() {
        return encoding + " " + sampleRate + " Hz, " + sampleSizeInBits
                + " bit, " + (channels == 1 ? "mono" : channels == 2 ? "stereo" : channels + " channels")
                + ", " + (bigEndian ? "big-endian" : "little-endian");
    }
}
