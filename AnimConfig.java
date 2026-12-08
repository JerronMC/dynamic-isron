package com.dynamicisron.app;

import android.content.Context;
import android.content.SharedPreferences;

/** All Dynamic IsRon settings. */
final class AnimConfig {
    static final int F_MUSIC = 1, F_TIMER = 2, F_CLOCK = 4, F_TORCH = 8, F_LOCK = 16, F_BATT = 32, F_NOTIF = 64;
    static final String[] ANIMS = {"Smooth", "Bouncy", "Snappy", "Custom"};
    static final int[] COLORS = {0xFFFFFFFF, 0xFFB44BFF, 0xFF3D8BFF, 0xFF2AD4FF, 0xFF34D399, 0xFFFFD23F, 0xFFFF6B6B, 0xFFFF5CCB};

    // island
    boolean islandOn = true, islandAlways = true;
    int islandX = 0, islandY = 6;          // dp offset from top-centre
    int islandZ = 100;                     // idle scale % (depth)
    int islandW = 104, islandH = 32;       // idle size (dp)  - set to your camera hole
    int expW = 340, expH = 150;            // expanded size (dp)
    int islandFeat = 127;
    // look
    boolean glass = true;
    int glassClear = 45;                   // 0..100 how see-through the glass is
    boolean betterOutline = false;         // V5: ring-style outline (like the iPhone lock pill)
    boolean pills = true, pillsKeep = false; // V5: stackable pill style
    int animStiff = 300, animDamp = 55;    // custom spring: stiffness, damping ratio %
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
        islandZ = clamp(sp.getInt("islandZ", islandZ), 70, 130);
        islandY = clamp(sp.getInt("islandY", islandY), -20, 120);
        islandW = clamp(sp.getInt("islandW", islandW), 50, 220);
        islandH = clamp(sp.getInt("islandH", islandH), 16, 70);
        expW = clamp(sp.getInt("expW", expW), 220, 420);
        expH = clamp(sp.getInt("expH", expH), 110, 260);
        islandFeat = sp.getInt("islandFeat", islandFeat);
        glass = sp.getBoolean("glass", glass);
        glassClear = clamp(sp.getInt("glassClear", glassClear), 0, 100);
        betterOutline = sp.getBoolean("betterOutline", betterOutline);
        pills = sp.getBoolean("pills", pills);
        pillsKeep = sp.getBoolean("pillsKeep", pillsKeep);
        animStiff = clamp(sp.getInt("animStiff", animStiff), 100, 900);
        animDamp = clamp(sp.getInt("animDamp", animDamp), 15, 120);
        outlineOn = sp.getBoolean("outlineOn", outlineOn);
        outlineColor = sp.getInt("outlineColor", outlineColor);
        outlineThick = clamp(sp.getInt("outlineThick", outlineThick), 1, 14);
        anim = clamp(sp.getInt("anim", anim), 0, 3);
        animSpeed = clamp(sp.getInt("animSpeed", animSpeed), 60, 180);
        sfx = sp.getBoolean("sfx", sfx);
        shadeFade = sp.getBoolean("shadeFade", shadeFade);
        lyrics = sp.getBoolean("lyrics", lyrics);
        autoLive = sp.getBoolean("autoLive", autoLive);
        setupDone = sp.getBoolean("setupDone", setupDone);
    }

    void save() {
        sp.edit().putBoolean("islandOn", islandOn).putBoolean("islandAlways", islandAlways)
                .putInt("islandX", islandX).putInt("islandZ", islandZ).putInt("islandY", islandY)
                .putInt("islandW", islandW).putInt("islandH", islandH)
                .putInt("expW", expW).putInt("expH", expH).putInt("islandFeat", islandFeat)
                .putBoolean("glass", glass).putInt("glassClear", glassClear).putBoolean("betterOutline", betterOutline)
                .putBoolean("pills", pills).putBoolean("pillsKeep", pillsKeep).putInt("animStiff", animStiff).putInt("animDamp", animDamp).putBoolean("outlineOn", outlineOn)
                .putInt("outlineColor", outlineColor).putInt("outlineThick", outlineThick)
                .putInt("anim", anim).putInt("animSpeed", animSpeed)
                .putBoolean("sfx", sfx).putBoolean("shadeFade", shadeFade)
                .putBoolean("lyrics", lyrics).putBoolean("autoLive", autoLive)
                .putBoolean("setupDone", setupDone).apply();
    }

    /** {stiffness, damping} for the current preset. Same maths the island uses, so the graph is exact. */
    float[] spring() {
        float k, c;
        switch (anim) {
            case 1: k = 340f; c = 17f; break;
            case 2: k = 620f; c = 44f; break;
            case 3: k = animStiff; c = 2f * (float) Math.sqrt(animStiff) * (animDamp / 100f); break;
            default: k = 260f; c = 27f;
        }
        float sp = animSpeed / 100f;
        return new float[]{k * sp * sp, c * sp};
    }

    private static int clamp(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }
}
