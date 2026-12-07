package com.dynamicisron.app;

import android.content.Context;
import android.content.SharedPreferences;

/** All Dynamic IsRon settings. */
final class AnimConfig {
    static final int F_MUSIC = 1, F_TIMER = 2, F_CLOCK = 4, F_TORCH = 8, F_LOCK = 16, F_BATT = 32, F_NOTIF = 64;
    static final String[] ANIMS = {"Smooth", "Bouncy", "Snappy"};
    static final int[] COLORS = {0xFFFFFFFF, 0xFFB44BFF, 0xFF3D8BFF, 0xFF2AD4FF, 0xFF34D399, 0xFFFFD23F, 0xFFFF6B6B, 0xFFFF5CCB};

    // island
    boolean islandOn = true, islandAlways = true;
    int islandX = 0, islandY = 6;          // dp offset from top-centre
    int islandW = 104, islandH = 32;       // idle size (dp)  - set to your camera hole
    int expW = 340, expH = 150;            // expanded size (dp)
    int islandFeat = 127;
    // look
    boolean glass = true;
    boolean outlineOn = true;
    int outlineColor = 0xFFB44BFF;
    int outlineThick = 3;                  // half-dp steps (3 = 1.5dp)
    // motion + behaviour
    int anim = 0;                          // 0 smooth, 1 bouncy, 2 snappy
    int animSpeed = 100;                   // 60..180 %
    boolean sfx = true, shadeFade = true, lyrics = true, autoLive = true;
    boolean setupDone = false;

    private final SharedPreferences sp;

    AnimConfig(Context c) {
        sp = c.getSharedPreferences("isron", Context.MODE_PRIVATE);
        islandOn = sp.getBoolean("islandOn", islandOn);
        islandAlways = sp.getBoolean("islandAlways", islandAlways);
        islandX = clamp(sp.getInt("islandX", islandX), -150, 150);
        islandY = clamp(sp.getInt("islandY", islandY), -20, 120);
        islandW = clamp(sp.getInt("islandW", islandW), 50, 220);
        islandH = clamp(sp.getInt("islandH", islandH), 16, 70);
        expW = clamp(sp.getInt("expW", expW), 220, 420);
        expH = clamp(sp.getInt("expH", expH), 110, 260);
        islandFeat = sp.getInt("islandFeat", islandFeat);
        glass = sp.getBoolean("glass", glass);
        outlineOn = sp.getBoolean("outlineOn", outlineOn);
        outlineColor = sp.getInt("outlineColor", outlineColor);
        outlineThick = clamp(sp.getInt("outlineThick", outlineThick), 1, 14);
        anim = clamp(sp.getInt("anim", anim), 0, 2);
        animSpeed = clamp(sp.getInt("animSpeed", animSpeed), 60, 180);
        sfx = sp.getBoolean("sfx", sfx);
        shadeFade = sp.getBoolean("shadeFade", shadeFade);
        lyrics = sp.getBoolean("lyrics", lyrics);
        autoLive = sp.getBoolean("autoLive", autoLive);
        setupDone = sp.getBoolean("setupDone", setupDone);
    }

    void save() {
        sp.edit().putBoolean("islandOn", islandOn).putBoolean("islandAlways", islandAlways)
                .putInt("islandX", islandX).putInt("islandY", islandY)
                .putInt("islandW", islandW).putInt("islandH", islandH)
                .putInt("expW", expW).putInt("expH", expH).putInt("islandFeat", islandFeat)
                .putBoolean("glass", glass).putBoolean("outlineOn", outlineOn)
                .putInt("outlineColor", outlineColor).putInt("outlineThick", outlineThick)
                .putInt("anim", anim).putInt("animSpeed", animSpeed)
                .putBoolean("sfx", sfx).putBoolean("shadeFade", shadeFade)
                .putBoolean("lyrics", lyrics).putBoolean("autoLive", autoLive)
                .putBoolean("setupDone", setupDone).apply();
    }

    private static int clamp(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }
}
