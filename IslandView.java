package com.dynamicisron.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

/** The Dynamic Island: spring-animated, liquid-glass, with Music / Timer / Clock / Torch / Face / Battery / Live pages. */
final class IslandView extends View {
    static final int P_MUSIC = 0, P_TIMER = 1, P_CLOCK = 2, P_TORCH = 3, P_LOCK = 4, P_BATT = 5, P_NOTIF = 6, P_LIVE = 100;
    private static final int A_PREV = 1, A_PLAY = 2, A_NEXT = 3, A_TORCH = 4, A_CANCEL = 5, A_START = 6, A_BACK = 7, A_COL = 10, A_CHIP = 20;
    private static final int T_MUSIC = 0, T_TIMER = 1, T_TORCH = 2, T_LIVE = 3, T_NOTIF = 4;
    private static final int[][] VALS = {{0, 1, 2, 3, 4, 5, 6, 7, 14, 30}, {0, 1, 2, 3, 4, 6, 8, 10, 12, 18},
            {0, 1, 2, 5, 10, 15, 20, 30, 45, 59}, {0, 5, 10, 15, 20, 30, 40, 45, 50, 59}};
    private static final int[] TMAX = {99, 23, 59, 59};
    private static final String[] TLAB = {"Days", "Hours", "Min", "Sec"};

    private final HyperService svc;
    private final AnimConfig cfg;
    private final float d;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rr = new RectF();
    private final RectF tmp = new RectF();
    private final Path path = new Path();
    private final RectF[] btn = new RectF[16];
    private final int[] btnId = new int[16];
    private final RectF[] col = new RectF[4];
    private int nBtn;
    private boolean reg = true;
    private final ArrayList<Integer> pages = new ArrayList<>();
    private int page, curPage = P_CLOCK, prevPage = -1, dir = 1;
    private float pt = 1f, ptV = 0f;
    private boolean expanded, touched, running, bigWindow;
    private float curW, curH, vW, vH, tW, tH;
    private long last, pageStart;
    private float downX, downY;
    private int openCol = -1;                 // timer drop-down that is open (-1 none)
    private int downTarget;                   // 0 none, 1 island, 100+i pill
    private long ignoreTouchUntil;
    private final int[] tVal = new int[4];
    private String title = "", artist = "", app = "", nTitle = "", nText = "";
    private boolean playing;
    private Lyrics.Data lyr;
    private int lyrState; // 0 none, 1 loading, 2 ready
    private float lyrF, torchGlow, bodyA;
    private Bitmap art;
    private boolean hidden;                   // control centre / shade is open
    private int lockState, lockMethod;        // 0 scanning, 1 unlocked, 2 failed ; 1 face, 2 fingerprint
    private long lockAt;
    // pill style (V5)
    private static final class Pill { int type, idx; String key; Bitmap icon; String title = "", text = ""; float h; long born; }
    private final ArrayList<Pill> pillList = new ArrayList<>();
    private final HashMap<String, Long> born = new HashMap<>(), until = new HashMap<>();
    private final HashSet<String> activeSet = new HashSet<>();
    private final ArrayList<String[]> nq = new ArrayList<>();      // {id, title, text, expireAt}
    private final HashMap<String, Bitmap> nqIcon = new HashMap<>();
    private final RectF[] pr = new RectF[6];
    private final RectF pb = new RectF();
    private final Rect srcR = new Rect();
    private final HashMap<String, Long> snooze = new HashMap<>();
    private long nid;
    private int lastStackKey = -1;
    private final Runnable autoCollapse = () -> setExpanded(false);

    IslandView(HyperService svc, AnimConfig cfg) {
        super(svc);
        this.svc = svc;
        this.cfg = cfg;
        d = svc.getResources().getDisplayMetrics().density;
        for (int i = 0; i < 16; i++) btn[i] = new RectF();
        for (int i = 0; i < 6; i++) pr[i] = new RectF();
        for (int i = 0; i < 4; i++) col[i] = new RectF();
        edge.setStyle(Paint.Style.STROKE);
        t.setTextAlign(Paint.Align.CENTER);
        applyConfig();
    }

    // ------------------------------------------------------------------ sizes

    private float idleW() { return cfg.islandW * d; }
    private float idleH() { return cfg.islandH * d; }
    private float expW() { return Math.min(getResources().getDisplayMetrics().widthPixels - 16 * d, cfg.expW * d); }
    private float maxH() { return Math.max(cfg.expH * 1.3f, 200f) * d; }
    private float pageH(int pg) {
        if (pg == P_MUSIC) return maxH();
        if (pg == P_NOTIF || pg >= P_LIVE) return Math.max(cfg.expH * 0.85f, 118f) * d;
        return cfg.expH * d;
    }
    private boolean compact() {
        return (playing && has(AnimConfig.F_MUSIC)) || (svc.timerLeft() > 0 && has(AnimConfig.F_TIMER))
                || (svc.torchOn && has(AnimConfig.F_TORCH)) || (cfg.autoLive && svc.liveCount() > 0);
    }
    private boolean has(int f) { return (cfg.islandFeat & f) != 0; }
    private float collW() { return idleW() + (compact() ? 56 * d : 0); } // wings stay small: never covers the status bar
    private boolean showIdle() { return cfg.islandAlways || compact() || expanded; }
    private float pad() { return 16 * d; }
    private float zs() { return cfg.islandZ / 100f; }
    private float zf() { return Math.max(1f, zs()); }
    private boolean wide() { return bigWindow || !pillList.isEmpty(); }
    private float stackH() { float h = 0; for (Pill q : pillList) h += q.h * d + 7 * d; return h; }
    int windowW() { return (int) Math.ceil((wide() ? expW() : collW()) * zf()) + (int) (2 * pad()); }
    int windowH() {
        float h = bigWindow ? maxH() * 1.1f : idleH() + (pillList.isEmpty() ? 0 : stackH() + 6 * d);
        return (int) Math.ceil(h * zf()) + (int) pad();
    }

    void applyConfig() {
        int keep = pages.isEmpty() || page >= pages.size() ? -1 : pages.get(page);
        pages.clear();
        if (has(AnimConfig.F_MUSIC)) pages.add(P_MUSIC);
        if (has(AnimConfig.F_TIMER)) pages.add(P_TIMER);
        if (has(AnimConfig.F_CLOCK)) pages.add(P_CLOCK);
        if (has(AnimConfig.F_TORCH)) pages.add(P_TORCH);
        if (has(AnimConfig.F_LOCK) && svc.locked()) pages.add(P_LOCK); // lock-screen only
        if (has(AnimConfig.F_BATT)) pages.add(P_BATT);
        if (cfg.autoLive) for (int i = 0; i < svc.liveCount(); i++) pages.add(P_LIVE + i);
        if (pages.isEmpty()) pages.add(P_CLOCK);
        page = Math.max(0, pages.indexOf(keep));
        if (curPage != P_NOTIF) curPage = pages.get(page);
        if (!expanded) { curW = tW = collW(); curH = tH = idleH(); }
        invalidate();
    }

    // ------------------------------------------------------------------ state

    void setLock(int state, int method) {
        lockState = state;
        lockMethod = method;
        lockAt = SystemClock.uptimeMillis();
        kick();
    }

    void setMusic(String ti, String ar, String ap, boolean pl, Bitmap cover) {
        String nt = ti == null ? "" : ti;
        if (!nt.equals(title) || pl != playing) activeSet.remove("music");
        art = cover;
        title = nt;
        artist = ar == null ? "" : ar;
        app = ap == null ? "" : ap;
        playing = pl;
        updatePills();
        retarget();
        kick();
    }

    void setLyrics(Lyrics.Data dt, int state) {
        lyr = dt;
        lyrState = state;
        lyrF = 0f;
        kick();
    }

    void setLive() { applyConfig(); retarget(); updatePills(); }

    void tick() { retarget(); updatePills(); if (!running) invalidate(); }

    private void retarget() {
        if (expanded) return;
        tW = collW();
        tH = idleH();
        kick();
    }

    void notif(String ti, String tx, Bitmap icon) {
        nTitle = ti;
        nText = tx;
        if (cfg.pills) {
            String id = "n" + (nid++);
            nq.add(0, new String[]{id, ti, tx, String.valueOf(SystemClock.uptimeMillis() + 6500)});
            if (icon != null) nqIcon.put(id, icon);
            while (nq.size() > 3) { String[] g = nq.remove(nq.size() - 1); nqIcon.remove(g[0]); }
            updatePills();
            kick();
        } else flashPage(P_NOTIF, 3200);
    }

    /** Control centre / notification shade: the island hides completely (and stops catching touches). */
    void shade(boolean on) {
        hidden = on && cfg.shadeFade;
        if (hidden) { ui.removeCallbacks(autoCollapse); touched = false; if (expanded) setExpanded(false); }
        animate().cancel();
        animate().alpha(hidden ? 0f : 1f).setDuration(hidden ? 120 : 220).start();
    }

    /** Pops the island open on a page for ms, then closes it again. */
    void flashPage(int pg, long ms) {
        if (expanded && touched) return;
        if (hidden) return;
        if (pg == P_LOCK && !has(AnimConfig.F_LOCK)) return;
        if (pg != P_NOTIF && pg != P_LOCK && !pages.contains(pg)) return;
        goPage(pg, 1);
        touched = false;
        setExpanded(true);
        ui.removeCallbacks(autoCollapse);
        ui.postDelayed(autoCollapse, ms);
    }

    private void goPage(int pg, int dr) {
        if (pg == curPage && expanded) return;
        if (expanded) { prevPage = curPage; pt = 0f; ptV = 0f; dir = dr; }
        curPage = pg;
        int ix = pages.indexOf(pg);
        if (ix >= 0) page = ix;
        pageStart = SystemClock.uptimeMillis();
        tH = pageH(curPage);
    }

    private void setExpanded(boolean e) {
        if (e == expanded) return;
        expanded = e;
        if (e) {
            bigWindow = true;
            svc.setIslandWindow(windowW(), windowH());
            pageStart = SystemClock.uptimeMillis();
            tW = expW();
            tH = pageH(curPage);
            Sfx.play(cfg, Sfx.OPEN);
        } else {
            ignoreTouchUntil = SystemClock.uptimeMillis() + 380; // taps while it is closing must not re-open it
            tW = collW();
            tH = idleH();
            prevPage = -1;
            pt = 1f;
            Sfx.play(cfg, Sfx.CLOSE);
        }
        kick();
    }

    // -------------------------------------------------------------- animation

    private float[] spring() { return cfg.spring(); }

    private void kick() {
        if (running) return;
        running = true;
        last = SystemClock.uptimeMillis();
        postOnAnimation(frame);
    }

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.032f, Math.max(0.001f, (now - last) / 1000f));
            last = now;
            float[] s = spring();
            boolean moving = false;
            vW += (s[0] * (tW - curW) - s[1] * vW) * dt;
            curW += vW * dt;
            vH += (s[0] * (tH - curH) - s[1] * vH) * dt;
            curH += vH * dt;
            if (!expanded) { // never undershoot the camera hole while closing: this was the close flicker
                if (curW < tW) { curW = tW; if (vW < 0) vW = 0; }
                if (curH < tH) { curH = tH; if (vH < 0) vH = 0; }
            }
            float bt = expanded ? 1f : 0f;
            bodyA += (bt - bodyA) * (1f - (float) Math.exp(-dt * (expanded ? 13f : 24f)));
            if (Math.abs(bt - bodyA) < 0.01f) bodyA = bt; else moving = true;
            if (Math.abs(tW - curW) > 0.4f || Math.abs(vW) > 4f || Math.abs(tH - curH) > 0.4f || Math.abs(vH) > 4f) moving = true;
            else { curW = tW; curH = tH; vW = vH = 0f; }
            if (pt < 1f || Math.abs(ptV) > 0.01f) {
                ptV += (s[0] * (1f - pt) - s[1] * ptV) * dt;
                pt += ptV * dt;
                if (Math.abs(1f - pt) < 0.003f && Math.abs(ptV) < 0.05f) { pt = 1f; ptV = 0f; prevPage = -1; } else moving = true;
            }
            if (expanded && curPage == P_MUSIC && lyr != null && lyr.t.length > 0) {
                float target = Math.max(0, lyrIndex());
                lyrF += (target - lyrF) * (1f - (float) Math.exp(-dt * 11f));
            }
            float tg = svc.torchOn ? 1f : 0f;
            torchGlow += (tg - torchGlow) * (1f - (float) Math.exp(-dt * 9f));
            invalidate();
            if (!expanded && !moving && bigWindow) { bigWindow = false; svc.setIslandWindow(windowW(), windowH()); }
            boolean young = false;
            long nw = SystemClock.uptimeMillis();
            for (Pill q : pillList) if (nw - q.born < 450) young = true;
            if (expanded || moving || young) postOnAnimation(this);
            else running = false;
        }
    };

    private int lyrIndex() {
        long pos = svc.musicPos();
        int idx = -1;
        for (int i = 0; i < lyr.t.length; i++) { if (lyr.t[i] <= pos) idx = i; else break; }
        return idx;
    }

    // -------------------------------------------------------------------- touch

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (hidden) return false;
        float z = zs(), cxv = getWidth() / 2f;
        float ex = cxv + (e.getX() - cxv) / z, ey = e.getY() / z;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                downX = ex; downY = ey;
                downTarget = 0;
                ui.removeCallbacks(autoCollapse);
                if (expanded) {
                    touched = true;
                    tmp.set(rr.left - 10f * d, -6f * d, rr.right + 10f * d, rr.bottom + 10f * d);
                    if (!tmp.contains(ex, ey)) { touched = false; setExpanded(false); return false; } // tap outside closes
                    downTarget = 1;
                    return true;
                }
                // closing / just closed: swallow nothing, so a tap can never re-open it by accident
                if (SystemClock.uptimeMillis() < ignoreTouchUntil || bigWindow) { touched = false; return false; }
                for (int k = 0; k < pillList.size() && k < 6; k++) if (pr[k].contains(ex, ey)) { downTarget = 100 + k; touched = true; return true; }
                tmp.set(rr.left - 8f * d, -6f * d, rr.right + 8f * d, idleH() + 8f * d);
                if (showIdle() && tmp.contains(ex, ey)) { downTarget = 1; touched = true; return true; }
                touched = false;
                return false;
            }
            case MotionEvent.ACTION_MOVE:
                return downTarget != 0;
            case MotionEvent.ACTION_CANCEL:
                touched = false;
                return true;
            case MotionEvent.ACTION_UP: {
                if (downTarget == 0) return false;
                float dx = ex - downX, dy = ey - downY;
                if (!expanded) {
                    if (downTarget >= 100) {
                        int k = downTarget - 100;
                        if (k < pillList.size()) {
                            if (dy < -26 * d) dismissPill(pillList.get(k)); else openPill(pillList.get(k));
                        }
                        return true;
                    }
                    if (playing && pages.contains(P_MUSIC)) goPage(P_MUSIC, 1);
                    else goPage(pages.get(Math.min(page, pages.size() - 1)), 1);
                    setExpanded(true);
                    schedClose();
                } else if (Math.abs(dx) > 45 * d && Math.abs(dx) > Math.abs(dy)) {
                    int n = pages.size();
                    int base = pages.indexOf(curPage) >= 0 ? pages.indexOf(curPage) : page;
                    int ni = (base + (dx < 0 ? 1 : n - 1)) % n;
                    openCol = -1;
                    goPage(pages.get(ni), dx < 0 ? 1 : -1);
                    Sfx.play(cfg, Sfx.PAGE);
                    kick();
                    schedClose();
                } else if (dy < -38 * d) {
                    touched = false;
                    openCol = -1;
                    setExpanded(false);
                } else {
                    int hit = -1;
                    for (int k = 0; k < nBtn; k++) if (btn[k].contains(ex, ey)) hit = btnId[k];
                    if (hit >= 0) { act(hit); schedClose(); }
                    else { touched = false; openCol = -1; setExpanded(false); }
                }
                return true;
            }
            default:
                return true;
        }
    }

    private void dismissPill(Pill q) {
        if (q.type == T_NOTIF) {
            for (int k = nq.size() - 1; k >= 0; k--) if (nq.get(k)[0].equals(q.key)) { nqIcon.remove(q.key); nq.remove(k); }
        } else snooze.put(q.key, SystemClock.uptimeMillis() + 60000);
        Sfx.play(cfg, Sfx.TICK);
        updatePills();
        invalidate();
    }

    private void openPill(Pill q) {
        int pg;
        switch (q.type) {
            case T_MUSIC: pg = P_MUSIC; break;
            case T_TIMER: pg = P_TIMER; break;
            case T_TORCH: pg = P_TORCH; break;
            case T_LIVE: pg = P_LIVE + q.idx; break;
            default:
                nTitle = q.title; nText = q.text;
                for (int k = nq.size() - 1; k >= 0; k--) if (nq.get(k)[0].equals(q.key)) { nqIcon.remove(q.key); nq.remove(k); }
                pg = P_NOTIF;
        }
        goPage(pg, 1);
        setExpanded(true);
        schedClose();
        updatePills();
    }

    private void schedClose() {
        ui.removeCallbacks(autoCollapse);
        ui.postDelayed(autoCollapse, 20000);
    }

    private void act(int id) {
        if (id >= A_CHIP && id < A_CHIP + 10) {
            if (openCol >= 0) { tVal[openCol] = VALS[openCol][id - A_CHIP]; Sfx.play(cfg, Sfx.TICK); }
            openCol = -1;
            invalidate();
            return;
        }
        if (id >= A_COL && id < A_COL + 4) { openCol = openCol == id - A_COL ? -1 : id - A_COL; Sfx.play(cfg, Sfx.TICK); invalidate(); return; }
        switch (id) {
            case A_BACK: openCol = -1; break;
            case A_PREV: svc.music(-1); Sfx.play(cfg, Sfx.TICK); break;
            case A_PLAY: svc.music(0); Sfx.play(cfg, Sfx.TICK); break;
            case A_NEXT: svc.music(1); Sfx.play(cfg, Sfx.TICK); break;
            case A_TORCH: svc.toggleTorch(); break;
            case A_CANCEL: HyperService.startTimer(0); Sfx.play(cfg, Sfx.OFF); break;
            case A_START: {
                long ms = ((tVal[0] * 24L + tVal[1]) * 60L + tVal[2]) * 60000L + tVal[3] * 1000L;
                if (ms > 0) { HyperService.startTimerMs(ms); Sfx.play(cfg, Sfx.ON); }
                break;
            }
            default: break;
        }
        invalidate();
    }

    // --------------------------------------------------------------------- draw

    @Override protected void onDraw(Canvas c) {
        float z = zs();
        c.save();
        c.scale(z, z, getWidth() / 2f, 0f);
        drawIsland(c);
        if (!expanded && bodyA < 0.05f && !pillList.isEmpty()) drawPills(c);
        c.restore();
    }

    /** Liquid-glass plate: tinted body, travelling sheen, bright inner rim. g = how "open" it is (0 = idle black pill). */
    private void plate(Canvas c, RectF b, float r, float g, float clearK) {
        int baseA = cfg.glass ? (int) (255 - 190f * (cfg.glassClear / 100f) * g * clearK) : 255;
        fill.setShader(null);
        fill.setColor(0xFF000000);
        fill.setAlpha(Math.max(40, baseA));
        c.drawRoundRect(b, r, r, fill);
        if (!cfg.glass || g <= 0.02f) return;
        float s = Math.min(1f, g * 1.5f);
        c.save();
        path.reset();
        path.addRoundRect(b, r, r, Path.Direction.CW);
        c.clipPath(path);
        fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, new int[]{0x4CFFFFFF, 0x0EFFFFFF, 0x227B5CFF, 0x402AD4FF},
                new float[]{0f, 0.42f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        fill.setAlpha((int) (255 * s));
        c.drawRoundRect(b, r, r, fill);
        float ph = (SystemClock.uptimeMillis() % 4800) / 4800f;
        float sx = b.left + b.width() * (0.12f + 0.76f * (0.5f + 0.5f * (float) Math.sin(ph * Math.PI * 2)));
        fill.setShader(new RadialGradient(sx, b.top + b.height() * 0.08f, Math.max(40f * d, Math.max(b.width(), b.height()) * 0.5f),
                new int[]{0x46FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        fill.setAlpha((int) (255 * s));
        c.drawRect(b, fill);
        fill.setShader(null);
        edge.setStrokeWidth(2.4f * d);
        edge.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, new int[]{0xB8FFFFFF, 0x10FFFFFF, 0x00FFFFFF, 0x66FFFFFF},
                new float[]{0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        edge.setAlpha((int) (255 * s));
        c.drawRoundRect(b, r, r, edge);
        edge.setShader(null);
        c.restore();
    }

    private void outline(Canvas c, RectF b, float r, float g) {
        edge.setShader(null);
        if (cfg.betterOutline) {
            // BETTER OUTLINE: soft thick ring + crisp inner line + outer glint (like the iPhone lock pill)
            float w = (cfg.outlineThick / 2f + 1.2f) * d;
            edge.setStrokeWidth(w);
            edge.setColor(cfg.outlineColor);
            edge.setAlpha(105);
            tmp.set(b.left + w / 2f, b.top + w / 2f, b.right - w / 2f, b.bottom - w / 2f);
            float r1 = Math.max(0f, r - w / 2f);
            c.drawRoundRect(tmp, r1, r1, edge);
            edge.setStrokeWidth(1.1f * d);
            edge.setColor(cfg.outlineColor);
            edge.setAlpha(255);
            float in = w + 0.6f * d;
            tmp.set(b.left + in, b.top + in, b.right - in, b.bottom - in);
            if (tmp.width() > 4f && tmp.height() > 4f) { float r2 = Math.max(0f, r - in); c.drawRoundRect(tmp, r2, r2, edge); }
            edge.setStrokeWidth(0.8f * d);
            edge.setColor(0x66FFFFFF);
            tmp.set(b.left + 0.4f * d, b.top + 0.4f * d, b.right - 0.4f * d, b.bottom - 0.4f * d);
            c.drawRoundRect(tmp, r, r, edge);
        } else if (cfg.outlineOn) {
            float w = cfg.outlineThick / 2f * d;
            edge.setStrokeWidth(w);
            edge.setColor(cfg.outlineColor);
            tmp.set(b.left + w / 2f, b.top + w / 2f, b.right - w / 2f, b.bottom - w / 2f);
            c.drawRoundRect(tmp, r, r, edge);
        } else if (cfg.glass && g > 0.02f) {
            edge.setStrokeWidth(1.1f * d);
            edge.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                    new int[]{0x80FFFFFF, 0x14FFFFFF, 0x40FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(b, r, r, edge);
            edge.setShader(null);
        }
    }

    private void drawIsland(Canvas c) {
        if (!showIdle() && curH <= idleH() + 1) return;
        float cx = getWidth() / 2f;
        float g = Math.max(0f, Math.min(1f, (curH - idleH()) / Math.max(1f, maxH() * 0.6f)));
        rr.set(cx - curW / 2f, 0f, cx + curW / 2f, curH);
        float r = Math.min(curH / 2f, 30f * d);
        plate(c, rr, r, g, 1f);
        outline(c, rr, r, g);

        float grow = Math.max(0f, Math.min(1f, (curH - idleH()) / Math.max(1f, pageH(curPage) - idleH())));
        float ba = Math.min(bodyA, grow > 0.5f ? Math.min(1f, (grow - 0.5f) / 0.5f) : 0f);
        if (ba > 0.01f) drawBody(c, ba);
        else if (!expanded && bodyA < 0.05f) drawCompact(c);
    }

    // ---- V5 pill style: icon + title + lines, stackable
    private boolean pvisible(String key, boolean active, long now) {
        if (!active) { activeSet.remove(key); return false; }
        Long sn = snooze.get(key);
        if (sn != null && now < sn) return false;
        if (cfg.pillsKeep) { activeSet.add(key); return true; }
        if (activeSet.add(key)) until.put(key, now + 5000);
        Long u = until.get(key);
        return u != null && now < u;
    }

    private Pill mk(int type, String key, int idx, float h, long now) {
        Pill q = new Pill();
        q.type = type; q.key = key; q.idx = idx; q.h = h;
        Long b = born.get(key);
        if (b == null) { b = now; born.put(key, b); }
        q.born = b;
        return q;
    }

    void updatePills() {
        long ms = SystemClock.uptimeMillis();
        ArrayList<Pill> nl = new ArrayList<>();
        if (cfg.pills && !hidden) {
            for (int k = nq.size() - 1; k >= 0; k--) if (Long.parseLong(nq.get(k)[3]) < ms) { nqIcon.remove(nq.get(k)[0]); nq.remove(k); }
            for (int k = 0; k < nq.size(); k++) {
                String[] n = nq.get(k);
                Pill q = mk(T_NOTIF, n[0], k, 58f, ms);
                q.icon = nqIcon.get(n[0]); q.title = n[1]; q.text = n[2];
                nl.add(q);
            }
            if (pvisible("music", playing && has(AnimConfig.F_MUSIC) && !title.isEmpty(), ms)) {
                Pill q = mk(T_MUSIC, "music", 0, 92f, ms);
                q.icon = art; q.title = title;
                nl.add(q);
            }
            if (pvisible("timer", svc.timerLeft() > 0 && has(AnimConfig.F_TIMER), ms)) nl.add(mk(T_TIMER, "timer", 0, 52f, ms));
            if (pvisible("torch", svc.torchOn && has(AnimConfig.F_TORCH), ms)) nl.add(mk(T_TORCH, "torch", 0, 52f, ms));
            if (cfg.autoLive) for (int k = 0; k < svc.liveCount(); k++) {
                HyperService.Live l = svc.live(k);
                if (l == null || !pvisible("live:" + l.key, true, ms)) continue;
                Pill q = mk(T_LIVE, "live:" + l.key, k, l.progress >= 0f ? 66f : 58f, ms);
                q.icon = l.icon; q.title = l.title; q.text = l.text;
                nl.add(q);
            }
        }
        while (nl.size() > 4) nl.remove(nl.size() - 1);
        HashSet<String> keys = new HashSet<>();
        int sig = nl.size();
        for (Pill q : nl) { keys.add(q.key); sig = sig * 31 + q.key.hashCode(); }
        born.keySet().retainAll(keys);
        pillList.clear();
        pillList.addAll(nl);
        if (sig != lastStackKey) {
            lastStackKey = sig;
            if (!bigWindow) svc.setIslandWindow(windowW(), windowH());
            kick();
        }
    }

    private void iconBox(Canvas c, Bitmap b, int vec, int vecRgb, float l, float t, float sz, float rad, float a) {
        tmp.set(l, t, l + sz, t + sz);
        if (b != null) {
            c.save();
            path.reset();
            path.addRoundRect(tmp, rad, rad, Path.Direction.CW);
            c.clipPath(path);
            srcR.set(0, 0, b.getWidth(), b.getHeight());
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            p.setAlpha((int) (255 * a));
            c.drawBitmap(b, srcR, tmp, p);
            c.restore();
        } else {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x33FFFFFF);
            c.drawRoundRect(tmp, rad, rad, p);
            Icons.draw(c, vec, tmp.centerX(), tmp.centerY(), sz * 0.3f, alphaOf(vecRgb, a), p);
        }
    }

    private void drawPills(Canvas c) {
        float cx = getWidth() / 2f;
        float pw = Math.min(expW(), getResources().getDisplayMetrics().widthPixels - 16f * d) * 0.94f;
        float y = idleH() + 8f * d;
        long nowT = SystemClock.uptimeMillis();
        for (int k = 0; k < pillList.size() && k < 6; k++) {
            Pill q = pillList.get(k);
            float t = Math.min(1f, (nowT - q.born) / 380f);
            float e = 1f - (float) Math.pow(1f - t, 3);
            float pop = t < 1f ? 1f + 0.05f * (float) Math.sin(t * Math.PI) : 1f; // liquid pop
            float w = pw * (1f - 0.025f * k), h = q.h * d;
            float yy = y - (1f - e) * 18f * d;
            pr[k].set(cx - w / 2f, y, cx + w / 2f, y + h);
            c.save();
            float sc = (0.86f + 0.14f * e) * pop;
            c.scale(sc, sc, cx, yy);
            c.saveLayerAlpha(cx - w / 2f - 6f * d, yy - 6f * d, cx + w / 2f + 6f * d, yy + h + 6f * d, (int) (255 * e));
            pb.set(cx - w / 2f, yy, cx + w / 2f, yy + h);
            float r = Math.min(h / 2f, 26f * d);
            plate(c, pb, r, 1f, 0.55f);
            outline(c, pb, r, 1f);
            float l = pb.left + 12f * d;
            float tx;
            switch (q.type) {
                case T_MUSIC: {
                    float sz = 58f * d;
                    iconBox(c, q.icon, Icons.NOTE, 0xFFFFFF, l, pb.centerY() - sz / 2f, sz, 13f * d, 1f);
                    tx = l + sz + 12f * d;
                    float mw = pb.right - tx - 40f * d;
                    txt(c, fit(q.title, mw, 14f, true), tx, pb.top + 23f * d, 14f, 0xFFFFFF, 1f, true, Paint.Align.LEFT);
                    String l1, l2, l3; boolean cur2 = true;
                    if (lyr != null && lyr.t.length > 0 && cfg.lyrics) {
                        int ix = Math.max(0, lyrIndex());
                        l1 = ix - 1 >= 0 ? lineOf(ix - 1) : "";
                        l2 = lineOf(ix);
                        l3 = ix + 1 < lyr.l.length ? lineOf(ix + 1) : "";
                    } else {
                        l1 = artist.isEmpty() ? "Unknown" : artist; l2 = app; l3 = lyrState == 1 && cfg.lyrics ? "Loading lyrics..." : ""; cur2 = false;
                    }
                    txt(c, fit(l1, mw, 11.5f, false), tx, pb.top + 42f * d, 11.5f, 0x9AA5B8, 1f, false, Paint.Align.LEFT);
                    txt(c, fit(l2, mw, 12.5f, cur2), tx, pb.top + 59f * d, 12.5f, cur2 ? 0xFFFFFF : 0x9AA5B8, 1f, cur2, Paint.Align.LEFT);
                    txt(c, fit(l3, mw, 11.5f, false), tx, pb.top + 76f * d, 11.5f, 0x9AA5B8, 1f, false, Paint.Align.LEFT);
                    float ph = (nowT % 900) / 900f;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFF34D399);
                    for (int b = 0; b < 4; b++) {
                        float bh = (4f + 9f * Math.abs((float) Math.sin((ph + b * 0.22f) * Math.PI * 2))) * d;
                        float bx = pb.right - 30f * d + b * 5f * d;
                        c.drawRoundRect(bx, pb.top + 18f * d - bh / 2f, bx + 3f * d, pb.top + 18f * d + bh / 2f, 2f * d, 2f * d, p);
                    }
                    break;
                }
                case T_TIMER: {
                    float sz = 34f * d;
                    iconBox(c, null, Icons.TIMER, 0xFFC857, l, pb.centerY() - sz / 2f, sz, 17f * d, 1f);
                    tx = l + sz + 12f * d;
                    txt(c, "Timer", tx, pb.top + 21f * d, 11f, 0x9AA5B8, 1f, true, Paint.Align.LEFT);
                    txt(c, fmtFull(svc.timerLeft()), tx, pb.top + 42f * d, 19f, 0xFFC857, 1f, true, Paint.Align.LEFT);
                    break;
                }
                case T_TORCH: {
                    float sz = 34f * d;
                    iconBox(c, null, Icons.TORCH, 0xFFE066, l, pb.centerY() - sz / 2f, sz, 17f * d, 1f);
                    tx = l + sz + 12f * d;
                    txt(c, "Flashlight", tx, pb.top + 22f * d, 14f, 0xFFFFFF, 1f, true, Paint.Align.LEFT);
                    txt(c, "On \u2022 tap to open", tx, pb.top + 40f * d, 11.5f, 0xFFE066, 1f, false, Paint.Align.LEFT);
                    break;
                }
                default: {
                    float sz = 36f * d;
                    int vec = q.type == T_LIVE ? (svc.live(q.idx) == null ? Icons.BELL : liveIcon(svc.live(q.idx).kind)) : Icons.BELL;
                    iconBox(c, q.icon, vec, 0x2AD4FF, l, pb.top + 11f * d, sz, 10f * d, 1f);
                    tx = l + sz + 12f * d;
                    float mw = pb.right - tx - 14f * d;
                    txt(c, fit(q.title, mw, 13.5f, true), tx, pb.top + 24f * d, 13.5f, 0xFFFFFF, 1f, true, Paint.Align.LEFT);
                    txt(c, fit(q.text, mw, 11.5f, false), tx, pb.top + 42f * d, 11.5f, 0x9AA5B8, 1f, false, Paint.Align.LEFT);
                    HyperService.Live lv = q.type == T_LIVE ? svc.live(q.idx) : null;
                    if (lv != null && lv.progress >= 0f) {
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(0x33FFFFFF);
                        tmp.set(tx, pb.top + 52f * d, pb.right - 14f * d, pb.top + 55f * d);
                        c.drawRoundRect(tmp, 2f * d, 2f * d, p);
                        p.setColor(0xFF2AD4FF);
                        tmp.right = tx + (pb.right - 14f * d - tx) * Math.min(1f, lv.progress);
                        c.drawRoundRect(tmp, 2f * d, 2f * d, p);
                    }
                }
            }
            c.restore();
            c.restore();
            y += q.h * d + 7f * d;
        }
        postInvalidateDelayed(110);
    }

    private String lineOf(int i) {
        if (lyr == null || i < 0 || i >= lyr.l.length) return "";
        return lyr.l[i].isEmpty() ? "\u266A" : lyr.l[i];
    }

    private void drawCompact(Canvas c) {
        if (!compact()) return;
        float cy = idleH() / 2f;
        if (playing && has(AnimConfig.F_MUSIC)) {
            float ph = (SystemClock.uptimeMillis() % 900) / 900f;
            p.setColor(0xFF34D399);
            for (int i = 0; i < 4; i++) {
                float h = (4f + 8f * Math.abs((float) Math.sin((ph + i * 0.22f) * Math.PI * 2))) * d;
                float x = rr.right - 24f * d + i * 5f * d;
                c.drawRoundRect(x, cy - h / 2f, x + 3f * d, cy + h / 2f, 2f * d, 2f * d, p);
            }
            Icons.draw(c, Icons.NOTE, rr.left + 14f * d, cy, 6f * d, 0xFFFFFFFF, p);
            postInvalidateDelayed(90);
        }
        long left = svc.timerLeft();
        if (left > 0 && has(AnimConfig.F_TIMER)) {
            txt(c, fmtShort(left), rr.right - 18f * d, cy + 3.5f * d, 10f, 0xFFC857, 1f, true, Paint.Align.CENTER);
            postInvalidateDelayed(500);
        }
        if (svc.torchOn && has(AnimConfig.F_TORCH)) {
            Icons.draw(c, Icons.TORCH, rr.left + 14f * d, cy, 6f * d, 0xFFFFE066, p);
        }
        if (cfg.autoLive && svc.liveCount() > 0) {
            HyperService.Live lv = svc.live(0);
            Icons.draw(c, lv == null ? Icons.BELL : liveIcon(lv.kind), rr.left + 14f * d, cy, 6f * d, 0xFF2AD4FF, p);
        }
    }

    private static String fmtShort(long ms) {
        long s = (ms + 999) / 1000;
        if (s >= 3600) return String.format(Locale.US, "%dh%02d", s / 3600, (s % 3600) / 60);
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    private static String fmtFull(long ms) {
        long s = (ms + 999) / 1000;
        long dd = s / 86400, hh = (s % 86400) / 3600, mm = (s % 3600) / 60, ss = s % 60;
        return dd > 0 ? String.format(Locale.US, "%d:%d:%02d:%02d", dd, hh, mm, ss)
                : String.format(Locale.US, "%d:%02d:%02d", hh, mm, ss);
    }

    private void txt(Canvas c, String s, float x, float y, float size, int rgb, float a, boolean bold, Paint.Align al) {
        t.setTextAlign(al);
        t.setTextSize(size * d);
        t.setFakeBoldText(bold);
        t.setColor(0xFF000000 | rgb);
        t.setAlpha((int) (255 * Math.max(0f, Math.min(1f, a))));
        c.drawText(s, x, y, t);
    }

    private String fit(String s, float maxW, float size, boolean bold) {
        t.setTextSize(size * d);
        t.setFakeBoldText(bold);
        return TextUtils.ellipsize(s, t, Math.max(10f, maxW), TextUtils.TruncateAt.END).toString();
    }

    private void drawBody(Canvas c, float a) {
        nBtn = 0;
        for (RectF b0 : btn) b0.setEmpty();
        // header band (left + right of the camera)
        float sideW = (rr.width() - idleW()) / 2f - 22f * d;
        float hy = idleH() / 2f + 4f * d;
        String hl = headerLabel(curPage);
        Icons.draw(c, headerIcon(curPage), rr.left + 22f * d, idleH() / 2f, 7f * d, alphaOf(0x9AA5B8, a), p);
        txt(c, fit(hl, sideW - 18f * d, 11f, true), rr.left + 34f * d, hy, 11f, 0x9AA5B8, a, true, Paint.Align.LEFT);
        String bt = svc.battery() + "%";
        txt(c, bt, rr.right - 16f * d, hy, 11f, svc.charging() ? 0x34D399 : 0x9AA5B8, a, true, Paint.Align.RIGHT);
        if (svc.charging()) Icons.draw(c, Icons.BOLT, rr.right - 16f * d - t.measureText(bt) - 8f * d, idleH() / 2f, 6f * d, alphaOf(0x34D399, a), p);

        if (pt < 1f && prevPage >= 0) {
            reg = false;
            c.save();
            c.translate(-dir * pt * 46f * d, 0);
            drawPage(c, prevPage, a * (1f - pt));
            c.restore();
            reg = true;
            c.save();
            c.translate(dir * (1f - pt) * 46f * d, 0);
            drawPage(c, curPage, a * Math.max(0f, Math.min(1f, pt)));
            c.restore();
        } else {
            drawPage(c, curPage, a);
        }
        // page dots
        if (curPage != P_NOTIF && pages.indexOf(curPage) >= 0 && pages.size() > 1) {
            for (int i = 0; i < pages.size(); i++) {
                p.setColor(i == page ? 0xFFFFFFFF : 0x66FFFFFF);
                p.setAlpha((int) ((i == page ? 255 : 110) * a));
                c.drawCircle(rr.centerX() + (i - (pages.size() - 1) / 2f) * 9f * d, rr.bottom - 8f * d, 2.3f * d, p);
            }
        }
    }

    private static int alphaOf(int rgb, float a) {
        return ((int) (255 * Math.max(0f, Math.min(1f, a))) << 24) | (rgb & 0xFFFFFF);
    }

    private int headerIcon(int pg) {
        switch (pg) {
            case P_MUSIC: return Icons.NOTE;
            case P_TIMER: return Icons.TIMER;
            case P_CLOCK: return Icons.CLOCK;
            case P_TORCH: return Icons.TORCH;
            case P_LOCK: return lockMethod == 2 ? Icons.FINGER : Icons.FACE;
            case P_BATT: return Icons.BATT;
            case P_NOTIF: return Icons.BELL;
            default:
                HyperService.Live l = svc.live(pg - P_LIVE);
                return l == null ? Icons.BELL : liveIcon(l.kind);
        }
    }

    static int liveIcon(String kind) {
        switch (kind) {
            case "Call": return Icons.CALL;
            case "Navigation": return Icons.NAV;
            case "Event": return Icons.CALENDAR;
            case "Progress": return Icons.DOWNLOAD;
            case "Timer": return Icons.TIMER;
            default: return Icons.BELL;
        }
    }

    private String headerLabel(int pg) {
        switch (pg) {
            case P_MUSIC: return app.isEmpty() ? "Music" : app;
            case P_TIMER: return "Timer";
            case P_CLOCK: return "Clock";
            case P_TORCH: return "Flashlight";
            case P_LOCK: return lockMethod == 2 ? "Fingerprint" : "Face Unlock";
            case P_BATT: return "Battery";
            case P_NOTIF: return "Notification";
            default: HyperService.Live l = svc.live(pg - P_LIVE); return l == null ? "Live" : l.app;
        }
    }

    private void drawPage(Canvas c, int pg, float a) {
        float cx = rr.centerX();
        float y0 = idleH();
        switch (pg) {
            case P_MUSIC: pageMusic(c, a, cx, y0); break;
            case P_TIMER: pageTimer(c, a, cx, y0); break;
            case P_CLOCK: pageClock(c, a, cx, y0); break;
            case P_TORCH: pageTorch(c, a, cx, y0); break;
            case P_LOCK: pageLock(c, a, cx, y0); break;
            case P_BATT:
                txt(c, svc.battery() + "%", cx, y0 + 52f * d, 38f, 0xFFFFFF, a, true, Paint.Align.CENTER);
                txt(c, svc.charging() ? "Charging" : "On battery", cx, y0 + 76f * d, 13f, svc.charging() ? 0x34D399 : 0x9AA5B8, a, false, Paint.Align.CENTER);
                break;
            case P_NOTIF: pageText(c, a, y0, "NOTIFICATION", nTitle, nText, -1, 0xB44BFF); break;
            default: {
                HyperService.Live l = svc.live(pg - P_LIVE);
                if (l != null) pageText(c, a, y0, l.kind.toUpperCase(Locale.US), l.title, l.text, l.progress, 0x2AD4FF);
            }
        }
    }

    private void pageText(Canvas c, float a, float y0, String kind, String ti, String tx, float prog, int accent) {
        float x = rr.left + 20f * d, w = rr.width() - 40f * d;
        txt(c, kind, x, y0 + 14f * d, 10f, accent, a, true, Paint.Align.LEFT);
        txt(c, fit(ti, w, 16f, true), x, y0 + 38f * d, 16f, 0xFFFFFF, a, true, Paint.Align.LEFT);
        txt(c, fit(tx, w, 12f, false), x, y0 + 57f * d, 12f, 0x9AA5B8, a, false, Paint.Align.LEFT);
        if (prog >= 0f) {
            p.setColor(0x33FFFFFF); p.setAlpha((int) (60 * a));
            tmp.set(x, y0 + 68f * d, x + w, y0 + 71f * d);
            c.drawRoundRect(tmp, 2f * d, 2f * d, p);
            p.setColor(0xFF000000 | accent); p.setAlpha((int) (255 * a));
            tmp.right = x + w * Math.min(1f, prog);
            c.drawRoundRect(tmp, 2f * d, 2f * d, p);
        }
    }

    // ---- music: SongName / 3 synced lyric lines / Creator + App
    private void pageMusic(Canvas c, float a, float cx, float y0) {
        float x = rr.left + 20f * d, w = rr.width() - 40f * d;
        String ti = title.isEmpty() ? "Nothing playing" : title;
        txt(c, fit(ti, w, 17f, true), x, y0 + 18f * d, 17f, 0xFFFFFF, a, true, Paint.Align.LEFT);

        float cy = y0 + 62f * d, lh = 25f * d;
        c.save();
        c.clipRect(rr.left + 10f * d, y0 + 28f * d, rr.right - 10f * d, y0 + 98f * d);
        if (lyr != null && lyr.t.length > 0 && cfg.lyrics) {
            int base = (int) Math.floor(lyrF);
            for (int i = base - 1; i <= base + 2; i++) {
                if (i < 0 || i >= lyr.l.length) continue;
                float off = i - lyrF, ao = Math.abs(off);
                if (ao > 1.6f) continue;
                float near = 1f - Math.min(1f, ao);
                float size = 12.5f + 3.5f * near;
                int rgb = near > 0.5f ? 0xFFFFFF : 0x9AA5B8;
                float al = a * Math.max(0f, 1f - ao * 0.62f);
                if (lyr.l[i].isEmpty()) { Icons.draw(c, Icons.NOTE, cx, cy + off * lh, 7f * d, alphaOf(rgb, al), p); continue; }
                String s = lyr.l[i];
                txt(c, fit(s, w, size, near > 0.5f), cx, cy + off * lh + 5f * d, size, rgb, al, near > 0.5f, Paint.Align.CENTER);
            }
        } else {
            boolean msg = cfg.lyrics && !title.isEmpty();
            if (msg) txt(c, lyrState == 1 ? "Loading lyrics..." : "No lyrics found", cx, cy + 5f * d, 13f, 0x9AA5B8, a, false, Paint.Align.CENTER);
            else Icons.draw(c, Icons.NOTE, cx, cy, 11f * d, alphaOf(0x6B7385, a), p);
        }
        c.restore();

        long dur = svc.musicDur();
        if (dur > 0) {
            float f = Math.max(0f, Math.min(1f, svc.musicPos() / (float) dur));
            p.setColor(0x33FFFFFF); p.setAlpha((int) (70 * a));
            tmp.set(x, y0 + 104f * d, x + w, y0 + 107f * d);
            c.drawRoundRect(tmp, 2f * d, 2f * d, p);
            p.setColor(0xFFFFFFFF); p.setAlpha((int) (230 * a));
            tmp.right = x + w * f;
            c.drawRoundRect(tmp, 2f * d, 2f * d, p);
        }
        float by = y0 + 130f * d;
        float side = rr.width() / 2f - 20f * d - 50f * d;
        txt(c, fit(artist.isEmpty() ? "Unknown" : artist, side, 12f, false), x, by + 4f * d, 12f, 0xC9D1E0, a, false, Paint.Align.LEFT);
        txt(c, fit(app, side, 11f, true), rr.right - 20f * d, by + 4f * d, 11f, 0x9AA5B8, a, true, Paint.Align.RIGHT);
        transport(c, 0, A_PREV, cx - 36f * d, by, a);
        transport(c, 1, A_PLAY, cx, by, a);
        transport(c, 2, A_NEXT, cx + 36f * d, by, a);
    }

    // ---- timer: tap a number -> drop-down list of values (no dragging)
    private void pageTimer(Canvas c, float a, float cx, float y0) {
        long left = svc.timerLeft();
        if (left > 0) {
            txt(c, fmtFull(left), cx, y0 + 56f * d, 36f, 0xFFC857, a, true, Paint.Align.CENTER);
            button(c, 0, A_CANCEL, cx, y0 + 92f * d, 96f * d, 28f * d, "Cancel", a);
            return;
        }
        if (openCol >= 0) {
            String[] nm = {"days", "hours", "minutes", "seconds"};
            txt(c, "Choose " + nm[openCol], cx, y0 + 17f * d, 12f, 0x9AA5B8, a, true, Paint.Align.CENTER);
            float cw = 44f * d, gap = 6f * d, x0 = cx - (5 * cw + 4 * gap) / 2f;
            for (int k = 0; k < 10; k++) {
                float bx = x0 + (k % 5) * (cw + gap) + cw / 2f, by = y0 + 42f * d + (k / 5) * 30f * d;
                chip(c, 1 + k, A_CHIP + k, bx, by, cw, 24f * d, String.valueOf(VALS[openCol][k]), VALS[openCol][k] == tVal[openCol], a);
            }
            button(c, 11, A_BACK, cx, y0 + 100f * d, 84f * d, 22f * d, "Back", a);
            return;
        }
        txt(c, "Tap a number to choose", cx, y0 + 15f * d, 11f, 0x9AA5B8, a, false, Paint.Align.CENTER);
        float cw = 62f * d, x0 = cx - cw * 2f;
        for (int i = 0; i < 4; i++) {
            float mx = x0 + cw * (i + 0.5f);
            col[i].set(mx - cw / 2f, y0 + 20f * d, mx + cw / 2f, y0 + 84f * d);
            if (reg) { btn[i].set(col[i]); btnId[i] = A_COL + i; nBtn = Math.max(nBtn, i + 1); }
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            p.setAlpha((int) (26 * a));
            tmp.set(col[i].left + 3f * d, col[i].top, col[i].right - 3f * d, col[i].bottom);
            c.drawRoundRect(tmp, 12f * d, 12f * d, p);
            txt(c, String.valueOf(tVal[i]), mx, y0 + 55f * d, 28f, tVal[i] > 0 ? 0xFFFFFF : 0x6B7385, a, true, Paint.Align.CENTER);
            txt(c, TLAB[i], mx, y0 + 70f * d, 10f, 0x9AA5B8, a, false, Paint.Align.CENTER);
            path.reset();
            path.moveTo(mx - 3.5f * d, y0 + 76f * d); path.lineTo(mx + 3.5f * d, y0 + 76f * d); path.lineTo(mx, y0 + 80f * d); path.close();
            p.setColor(0xFF9AA5B8); p.setAlpha((int) (200 * a));
            c.drawPath(path, p);
        }
        if (tVal[0] + tVal[1] + tVal[2] + tVal[3] > 0)
            button(c, 11, A_START, cx, y0 + 101f * d, 96f * d, 24f * d, "Start", a);
    }

    private void chip(Canvas c, int slot, int id, float x, float y, float w, float h, String text, boolean sel, float a) {
        tmp.set(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f);
        if (reg) { btn[slot].set(tmp); btnId[slot] = id; nBtn = Math.max(nBtn, slot + 1); }
        p.setStyle(Paint.Style.FILL);
        p.setColor(sel ? 0xFFB44BFF : 0xFFFFFFFF);
        p.setAlpha((int) ((sel ? 210 : 40) * a));
        c.drawRoundRect(tmp, h / 2f, h / 2f, p);
        txt(c, text, x, y + 4.5f * d, 12.5f, 0xFFFFFF, a, true, Paint.Align.CENTER);
    }

    // ---- clock: Time / Date M/D/Y / Event, with a ringing bell when an alarm is set
    private void pageClock(Canvas c, float a, float cx, float y0) {
        Date now = new Date();
        boolean h24 = DateFormat.is24HourFormat(getContext());
        String tm = DateFormat.format(h24 ? "HH:mm" : "h:mm", now).toString();
        txt(c, tm, cx, y0 + 46f * d, 42f, 0xFFFFFF, a, true, Paint.Align.CENTER);
        if (!h24) txt(c, DateFormat.format("a", now).toString(), cx + t.measureText(tm) / 2f + 14f * d, y0 + 46f * d, 12f, 0x9AA5B8, a, true, Paint.Align.LEFT);
        txt(c, DateFormat.format("M/d/yyyy", now).toString(), cx, y0 + 68f * d, 14f, 0xC9D1E0, a, false, Paint.Align.CENTER);
        String ev = svc.eventLine();
        txt(c, fit(ev, rr.width() - 56f * d, 12f, false), cx, y0 + 90f * d, 12f, 0xB44BFF, a, true, Paint.Align.CENTER);
        long al = svc.alarmAt();
        if (al > 0) {
            float bx = rr.right - 40f * d, by = y0 + 34f * d;
            float ph = (SystemClock.uptimeMillis() % 1800) / 1800f;
            float ang = ph < 0.5f ? (float) (Math.sin(ph * Math.PI * 14) * 16 * (1 - ph * 2)) : 0f;
            c.save();
            c.rotate(ang, bx, by - 10f * d);
            bell(c, bx, by, a);
            c.restore();
            txt(c, DateFormat.format(h24 ? "HH:mm" : "h:mm a", new Date(al)).toString(), bx, by + 26f * d, 10f, 0xFFC857, a, true, Paint.Align.CENTER);
            postInvalidateDelayed(40);
        } else postInvalidateDelayed(1000);
    }

    private void bell(Canvas c, float x, float y, float a) {
        p.setColor(0xFFFFC857);
        p.setAlpha((int) (255 * a));
        path.reset();
        path.moveTo(x - 11f * d, y + 8f * d);
        path.quadTo(x - 9f * d, y + 6f * d, x - 8f * d, y - 2f * d);
        path.cubicTo(x - 8f * d, y - 14f * d, x + 8f * d, y - 14f * d, x + 8f * d, y - 2f * d);
        path.quadTo(x + 9f * d, y + 6f * d, x + 11f * d, y + 8f * d);
        path.close();
        c.drawPath(path, p);
        c.drawCircle(x, y + 12f * d, 3f * d, p);
        c.drawCircle(x, y - 14f * d, 2f * d, p);
    }

    // ---- flashlight: real flashlight icon, tap to toggle
    private void pageTorch(Canvas c, float a, float cx, float y0) {
        float cy = y0 + 46f * d;
        btn[0].set(rr.left + 10f * d, y0 + 4f * d, rr.right - 10f * d, rr.bottom - 14f * d);
        btnId[0] = A_TORCH;
        if (reg) nBtn = Math.max(nBtn, 1);
        float g = torchGlow;
        if (g > 0.02f) {
            for (int i = 0; i < 5; i++) {
                float ang = (float) Math.toRadians(-90 + (i - 2) * 22);
                p.setColor(0xFFFFE066);
                p.setAlpha((int) (200 * g * a));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f * d);
                p.setStrokeCap(Paint.Cap.ROUND);
                float r0 = 30f * d, r1 = (36f + 12f * g) * d;
                c.drawLine(cx + (float) Math.cos(ang) * r0, cy - 8f * d + (float) Math.sin(ang) * r0,
                        cx + (float) Math.cos(ang) * r1, cy - 8f * d + (float) Math.sin(ang) * r1, p);
            }
            p.setStyle(Paint.Style.FILL);
        }
        int body = svc.torchOn ? 0xFFFFE066 : 0xFFC4CBD8;
        int dark = svc.torchOn ? 0xFFE0A800 : 0xFF6B7385;
        p.setStyle(Paint.Style.FILL);
        // head (flared)
        path.reset();
        path.moveTo(cx - 15f * d, cy - 24f * d);
        path.lineTo(cx + 15f * d, cy - 24f * d);
        path.lineTo(cx + 9f * d, cy - 8f * d);
        path.lineTo(cx - 9f * d, cy - 8f * d);
        path.close();
        p.setColor(body); p.setAlpha((int) (255 * a));
        c.drawPath(path, p);
        // lens
        p.setColor(svc.torchOn ? 0xFFFFFFFF : 0xFF2A2F3A); p.setAlpha((int) (255 * a));
        tmp.set(cx - 12f * d, cy - 26f * d, cx + 12f * d, cy - 21f * d);
        c.drawOval(tmp, p);
        // body
        p.setColor(body); p.setAlpha((int) (255 * a));
        tmp.set(cx - 9f * d, cy - 9f * d, cx + 9f * d, cy + 26f * d);
        c.drawRoundRect(tmp, 5f * d, 5f * d, p);
        // grip rings + button
        p.setColor(dark); p.setAlpha((int) (255 * a));
        c.drawRect(cx - 9f * d, cy + 8f * d, cx + 9f * d, cy + 10f * d, p);
        c.drawRect(cx - 9f * d, cy + 16f * d, cx + 9f * d, cy + 18f * d, p);
        tmp.set(cx - 3f * d, cy - 4f * d, cx + 3f * d, cy + 4f * d);
        c.drawRoundRect(tmp, 3f * d, 3f * d, p);
        txt(c, svc.torchOn ? "Tap to turn off" : "Tap to turn on", cx, y0 + 102f * d, 12.5f, svc.torchOn ? 0xFFE066 : 0x9AA5B8, a, true, Paint.Align.CENTER);
    }

    // ---- lock screen: Face or Fingerprint scan -> Locked (scanning) / Unlocked / Failed
    private void pageLock(Canvas c, float a, float cx, float y0) {
        float el = (SystemClock.uptimeMillis() - lockAt) / 1000f;
        int st = lockState;
        int tone = st == 1 ? 0x34D399 : st == 2 ? 0xFF6B6B : 0x3D8BFF;
        boolean finger = lockMethod == 2;
        float gy = y0 + 32f * d;
        float shake = st == 2 ? (float) Math.sin(el * 38f) * 7f * d * Math.max(0f, 1f - el * 1.6f) : 0f;
        c.save();
        c.translate(shake, 0f);
        if (finger) {
            if (st == 0) for (int k = 0; k < 3; k++) {
                float ph = (el * 0.9f + k / 3f) % 1f;
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.6f * d);
                p.setColor(0xFF3D8BFF); p.setAlpha((int) (150 * (1f - ph) * a));
                c.drawCircle(cx, gy, (15f + 22f * ph) * d, p);
            }
            Icons.draw(c, Icons.FINGER, cx, gy, 19f * d, alphaOf(st == 0 ? 0xFFFFFF : tone, a), p);
            if (st == 0) {
                float sy = gy - 19f * d + 38f * d * (0.5f + 0.5f * (float) Math.sin(el * 4.5f));
                p.setStyle(Paint.Style.FILL); p.setColor(0xFF3D8BFF); p.setAlpha((int) (210 * a));
                c.drawRoundRect(cx - 20f * d, sy - d, cx + 20f * d, sy + d, d, d, p);
            }
        } else {
            float s = 22f * d, k = 9f * d;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth((3f + (st == 0 ? 0.6f * (float) Math.sin(el * 6f) : 0f)) * d);
            p.setColor(0xFF000000 | (st == 0 ? 0xFFFFFF : tone));
            p.setAlpha((int) (255 * a));
            for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
                float px = cx + sx * s, py = gy + sy * s;
                path.reset();
                path.moveTo(px - sx * k, py); path.lineTo(px, py); path.lineTo(px, py - sy * k);
                c.drawPath(path, p);
            }
            p.setStrokeWidth(2.6f * d);
            c.drawLine(cx - 8f * d, gy - 8f * d, cx - 8f * d, gy - 3f * d, p);
            c.drawLine(cx + 8f * d, gy - 8f * d, cx + 8f * d, gy - 3f * d, p);
            path.reset();
            path.moveTo(cx, gy - 6f * d); path.lineTo(cx - 2f * d, gy + 3f * d); path.lineTo(cx + 1f * d, gy + 3f * d);
            c.drawPath(path, p);
            tmp.set(cx - 8f * d, gy + 2f * d, cx + 8f * d, gy + 13f * d);
            if (st == 2) { // sad mouth when it failed
                tmp.set(cx - 8f * d, gy + 8f * d, cx + 8f * d, gy + 19f * d);
                c.drawArc(tmp, 200, 140, false, p);
            } else c.drawArc(tmp, 20, 140, false, p);
            if (st == 0) {
                float sy = gy - s + (s * 2f) * (0.5f + 0.5f * (float) Math.sin(el * 5f));
                p.setStyle(Paint.Style.FILL); p.setColor(0xFF3D8BFF); p.setAlpha((int) (210 * a));
                c.drawRoundRect(cx - s, sy - d, cx + s, sy + d, d, d, p);
            }
        }
        c.restore();
        p.setStyle(Paint.Style.FILL);
        String what = finger ? "Fingerprint" : "Face";
        String msg = st == 1 ? "Unlocked" : st == 2 ? what + " not recognized" : "Locked";
        txt(c, msg, cx, y0 + 78f * d, st == 2 ? 14.5f : 16f, tone, a, true, Paint.Align.CENTER);
        // badge: lock while scanning, check when unlocked, cross when failed
        float pop = Math.min(1f, el / 0.35f);
        float sc = Math.max(0.01f, pop < 1f ? pop * 1.15f : 1f);
        float iy = y0 + 100f * d, ir = 11f * d * sc;
        p.setColor(0xFF000000 | tone); p.setAlpha((int) (255 * a));
        c.drawCircle(cx, iy, ir, p);
        if (st == 0) Icons.draw(c, Icons.LOCK, cx, iy, 6f * d * sc, alphaOf(0x000000, a), p);
        else {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.6f * d); p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xFF000000); p.setAlpha((int) (255 * a));
            float q = 5f * d * sc;
            path.reset();
            if (st == 2) { path.moveTo(cx - q, iy - q); path.lineTo(cx + q, iy + q); path.moveTo(cx + q, iy - q); path.lineTo(cx - q, iy + q); }
            else { path.moveTo(cx - q, iy); path.lineTo(cx - q * 0.3f, iy + q * 0.75f); path.lineTo(cx + q, iy - q * 0.7f); }
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        }
        postInvalidateDelayed(16);
    }

    private void button(Canvas c, int slot, int id, float x, float y, float w, float h, String text, float a) {
        tmp.set(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f);
        if (reg) { btn[slot].set(tmp); btnId[slot] = id; nBtn = Math.max(nBtn, slot + 1); }
        p.setColor(0xFFFFFFFF);
        p.setAlpha((int) (46 * a));
        c.drawRoundRect(tmp, h / 2f, h / 2f, p);
        txt(c, text, x, y + 4.5f * d, 12.5f, 0xFFFFFF, a, true, Paint.Align.CENTER);
    }

    private void transport(Canvas c, int slot, int id, float x, float y, float a) {
        if (reg) { btn[slot].set(x - 18f * d, y - 18f * d, x + 18f * d, y + 18f * d); btnId[slot] = id; nBtn = Math.max(nBtn, slot + 1); }
        p.setColor(0xFFFFFFFF);
        p.setAlpha((int) (255 * a));
        p.setStyle(Paint.Style.FILL);
        float s = 8f * d;
        path.reset();
        if (id == A_PLAY) {
            if (playing) {
                c.drawRoundRect(x - s * 0.85f, y - s, x - s * 0.2f, y + s, 2f * d, 2f * d, p);
                c.drawRoundRect(x + s * 0.2f, y - s, x + s * 0.85f, y + s, 2f * d, 2f * d, p);
            } else {
                path.moveTo(x - s * 0.7f, y - s);
                path.lineTo(x + s, y);
                path.lineTo(x - s * 0.7f, y + s);
                path.close();
                c.drawPath(path, p);
            }
        } else {
            float dr = id == A_NEXT ? 1f : -1f;
            for (int k = 0; k < 2; k++) {
                float o = (k - 0.5f) * s * 1.0f * dr;
                path.reset();
                path.moveTo(x + o - dr * s * 0.5f, y - s * 0.75f);
                path.lineTo(x + o + dr * s * 0.5f, y);
                path.lineTo(x + o - dr * s * 0.5f, y + s * 0.75f);
                path.close();
                c.drawPath(path, p);
            }
        }
    }
}
