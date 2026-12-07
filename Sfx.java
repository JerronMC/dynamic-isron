package com.dynamicisron.app;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;

/** Tiny synthesized sound effects (no audio files needed). */
final class Sfx {
    static final int TICK = 0, OPEN = 1, CLOSE = 2, ON = 3, OFF = 4, OK = 5, FAIL = 6, DONE = 7, PAGE = 8;
    private static final int RATE = 22050;
    private static final Handler H = new Handler(Looper.getMainLooper());

    private Sfx() { }

    static void play(AnimConfig cfg, int type) {
        if (cfg == null || !cfg.sfx) return;
        try {
            short[] s = make(type);
            final AudioTrack at = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(s.length * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC).build();
            at.write(s, 0, s.length);
            at.play();
            H.postDelayed(() -> { try { at.release(); } catch (Throwable ignored) { } }, s.length * 1000L / RATE + 250);
        } catch (Throwable ignored) { }
    }

    /** One note: sweeps f0 -> f1 over ms with a soft attack and exponential decay. */
    private static void note(short[] b, int at, float f0, float f1, int ms, float vol) {
        int n = RATE * ms / 1000;
        double ph = 0;
        for (int i = 0; i < n && at + i < b.length; i++) {
            float t = i / (float) n;
            double f = f0 + (f1 - f0) * t;
            ph += 2 * Math.PI * f / RATE;
            float env = (float) Math.exp(-4.5 * t) * Math.min(1f, i / 80f);
            b[at + i] += (short) (Math.sin(ph) * env * vol * 12000);
        }
    }

    private static short[] make(int type) {
        short[] b = new short[RATE * 6 / 10];
        int g = RATE * 85 / 1000;
        switch (type) {
            case TICK: note(b, 0, 1500, 1200, 28, 0.7f); break;
            case PAGE: note(b, 0, 900, 1100, 40, 0.5f); break;
            case OPEN: note(b, 0, 520, 980, 110, 0.8f); break;
            case CLOSE: note(b, 0, 900, 480, 100, 0.7f); break;
            case ON: note(b, 0, 620, 620, 70, 0.8f); note(b, g, 930, 930, 110, 0.8f); break;
            case OFF: note(b, 0, 930, 930, 70, 0.7f); note(b, g, 620, 560, 120, 0.7f); break;
            case OK: note(b, 0, 660, 660, 80, 0.7f); note(b, g, 880, 880, 80, 0.7f); note(b, 2 * g, 1320, 1320, 140, 0.7f); break;
            case FAIL: note(b, 0, 300, 260, 130, 0.9f); note(b, g * 2, 260, 200, 180, 0.9f); break;
            default: for (int i = 0; i < 3; i++) note(b, i * g * 2, 1250, 1250, 90, 0.8f); break;
        }
        return b;
    }
}
