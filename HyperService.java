package com.dynamicisron.app;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.Vibrator;
import android.provider.CalendarContract;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Hosts the Dynamic Island over every app and feeds them music, timer, torch, calendar, alarms and live activities. */
public class HyperService extends AccessibilityService {
    static HyperService inst;

    static final class Live {
        String key, app = "", kind = "Live", title = "", text = "";
        float progress = -1f;
        Bitmap icon;
    }

    IslandView island;
    private WindowManager wm;
    private AnimConfig cfg;
    private WindowManager.LayoutParams ilp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private long timerEnd;
    boolean torchOn;
    private String torchId;
    private CameraManager cam;
    private MediaSessionManager msm;
    private MediaController mc;
    private PlaybackState ps;
    private long dur;
    private String lyricsKey = "";
    private int batt = 100;
    private boolean charging, registered;
    private final LinkedHashMap<String, Live> live = new LinkedHashMap<>();
    private volatile String evTitle = "";
    private volatile long evAt;
    private long announced, lastEvRead;
    private boolean shadeOn;
    private long shadeAt, lastFail;
    private int unlockMethod;                       // 0 unknown, 1 face, 2 fingerprint
    private final HashMap<String, Bitmap> iconCache = new HashMap<>();

    AnimConfig cfg() { return cfg; }

    // ----------------------------------------------------------------- statics

    static void refresh() {
        final HyperService s = inst;
        if (s != null) s.h.post(s::build);
    }

    static void preview(final int page) {
        final HyperService s = inst;
        if (s != null) s.h.post(() -> { if (s.island != null) s.island.flashPage(page, 3000); });
    }

    static boolean startTimer(int minutes) { return startTimerMs(minutes * 60000L); }

    /** ms = 0 cancels. */
    static boolean startTimerMs(long ms) {
        HyperService s = inst;
        if (s == null) return false;
        s.timerEnd = ms > 0 ? System.currentTimeMillis() + ms : 0L;
        if (s.island != null) s.island.tick();
        return true;
    }

    long timerLeft() { return timerEnd > 0 ? Math.max(0L, timerEnd - System.currentTimeMillis()) : 0L; }

    boolean locked() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isKeyguardLocked();
    }

    int battery() { return batt; }
    boolean charging() { return charging; }

    // ------------------------------------------------------------ icons / shade

    /** App logo as a small bitmap (cached). */
    Bitmap appIcon(String pkg) {
        Bitmap b = iconCache.get(pkg);
        if (b != null) return b;
        try {
            Drawable dr = getPackageManager().getApplicationIcon(pkg);
            b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            dr.setBounds(0, 0, 96, 96);
            dr.draw(c);
            iconCache.put(pkg, b);
        } catch (Throwable ignored) { }
        return b;
    }

    private void setShade(boolean on) {
        if (on) shadeAt = System.currentTimeMillis();
        if (on == shadeOn) return;
        shadeOn = on;
        if (island != null) island.shade(on);
    }

    /** True while the active window really is SystemUI (shade / control centre). */
    private boolean sysuiActive() {
        try {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            if (r == null) return false;
            CharSequence p = r.getPackageName();
            return p != null && p.toString().contains("systemui");
        } catch (Throwable t) { return false; }
    }

    private void lockAnnounce(AccessibilityEvent e) {
        if (cfg == null || (cfg.islandFeat & AnimConfig.F_LOCK) == 0) return;
        String s = "";
        if (e.getText() != null) for (CharSequence cs : e.getText()) if (cs != null) s += " " + cs;
        if (e.getContentDescription() != null) s += " " + e.getContentDescription();
        s = s.toLowerCase(Locale.US);
        if (s.isEmpty()) return;
        int m = s.contains("finger") || s.contains("touch") || s.contains("sensor") ? 2
                : s.contains("face") || s.contains("look") ? 1 : 0;
        if (m != 0) unlockMethod = m;
        boolean fail = s.contains("not recognized") || s.contains("try again") || s.contains("couldn't")
                || s.contains("could not") || s.contains("failed") || s.contains("didn't") || s.contains("unable")
                || s.contains("doesn't match") || s.contains("not match");
        long now = System.currentTimeMillis();
        if (fail && now - lastFail > 1500) {
            lastFail = now;
            island.setLock(2, unlockMethod);
            island.flashPage(IslandView.P_LOCK, 2200);
            Sfx.play(cfg, Sfx.FAIL);
            try { Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE); if (v != null) v.vibrate(120); } catch (Throwable ignored) { }
        }
    }

    // --------------------------------------------------------------- live items

    int liveCount() { return live.size(); }

    Live live(int i) {
        int n = 0;
        for (Live l : live.values()) if (n++ == i) return l;
        return null;
    }

    void liveSet(Live l) {
        boolean isNew = !live.containsKey(l.key);
        live.put(l.key, l);
        if (island != null) {
            island.setLive();
            if (isNew && !cfg.pills) island.flashPage(IslandView.P_LIVE + liveIndex(l.key), 2600);
        }
    }

    void liveRemove(String key) {
        if (live.remove(key) != null && island != null) island.setLive();
    }

    private int liveIndex(String key) {
        int n = 0;
        for (String k : live.keySet()) { if (k.equals(key)) return n; n++; }
        return 0;
    }

    // ------------------------------------------------------- clock / calendar

    String eventLine() {
        String ti = evTitle;
        if (ti == null || ti.isEmpty()) {
            return checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
                    ? "No upcoming events" : "Allow Calendar for events";
        }
        long now = System.currentTimeMillis();
        if (evAt <= now) return "Now \u2022 " + ti;
        boolean h24 = DateFormat.is24HourFormat(this);
        return DateFormat.format(h24 ? "HH:mm" : "h:mm a", new Date(evAt)) + " \u2022 " + ti;
    }

    long alarmAt() {
        try {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            AlarmManager.AlarmClockInfo i = am.getNextAlarmClock();
            return i == null ? 0 : i.getTriggerTime();
        } catch (Throwable t) { return 0; }
    }

    private void readEvent() {
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return;
        new Thread(() -> {
            String ti = "";
            long at = 0;
            long now = System.currentTimeMillis();
            try {
                Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
                ContentUris.appendId(b, now);
                ContentUris.appendId(b, now + 24L * 3600000L);
                Cursor c = getContentResolver().query(b.build(), new String[]{CalendarContract.Instances.TITLE,
                        CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY},
                        null, null, CalendarContract.Instances.BEGIN + " ASC");
                if (c != null) {
                    while (c.moveToNext()) {
                        if (c.getInt(3) == 1 || c.getLong(2) < now) continue;
                        ti = c.getString(0) == null ? "Event" : c.getString(0);
                        at = c.getLong(1);
                        break;
                    }
                    c.close();
                }
            } catch (Throwable ignored) { }
            evTitle = ti;
            evAt = at;
        }, "cal").start();
    }

    // --------------------------------------------------------------- lifecycle

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (island == null || e == null) return;
        int type = e.getEventType();
        String pkg = String.valueOf(e.getPackageName());
        boolean sysui = pkg.contains("systemui");
        if (type == AccessibilityEvent.TYPE_ANNOUNCEMENT) { if (sysui && locked()) lockAnnounce(e); return; }
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (!sysui) { setShade(false); return; }
        // V5: only the real shade / control-centre windows count. Volume, toasts, heads-up, keyguard,
        // dialogs and every other SystemUI window used to wrongly fade the island.
        String cls = String.valueOf(e.getClassName());
        boolean noise = cls.contains("Volume") || cls.contains("Toast") || cls.contains("Heads") || cls.contains("Dialog")
                || cls.contains("Keyguard") || cls.contains("Bouncer") || cls.contains("Recents") || cls.contains("Navigation");
        boolean shade = !noise && (cls.contains("NotificationShade") || cls.contains("QuickSettings") || cls.contains("ControlCenter")
                || cls.contains("NotificationPanel") || cls.contains("QSPanel") || cls.contains("StatusBarWindow"));
        if (shade && cfg != null && cfg.shadeFade) setShade(true);
    }

    @Override public void onInterrupt() { }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        inst = this;
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        initTorch();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        Intent sticky = registerReceiver(rx, f);
        registered = true;
        readBattery(sticky);
        build();
        readEvent();
        h.postDelayed(tick, 1000);
    }

    @Override public boolean onUnbind(Intent i) {
        teardown();
        h.removeCallbacksAndMessages(null);
        if (registered) { try { unregisterReceiver(rx); } catch (Throwable ignored) { } registered = false; }
        if (inst == this) inst = null;
        return super.onUnbind(i);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (timerEnd > 0 && System.currentTimeMillis() >= timerEnd) {
                timerEnd = 0;
                try { Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE); if (v != null) v.vibrate(600); } catch (Throwable ignored) { }
                if (cfg != null) Sfx.play(cfg, Sfx.DONE);
                if (island != null) island.notif("Timer", "Time's up", null);
            }
            long now = System.currentTimeMillis();
            if (now - lastEvRead > 30000) { lastEvRead = now; readEvent(); }
            // calendar event starting within 10 minutes pops up by itself
            if (evAt > now && evAt - now < 600000 && announced != evAt && island != null && cfg != null && cfg.autoLive) {
                announced = evAt;
                island.notif("Event \u2022 in " + Math.max(1, (evAt - now) / 60000) + " min", evTitle, null);
                Sfx.play(cfg, Sfx.OK);
            }
            if (shadeOn) {
                long age = now - shadeAt;
                if (age > 700 && (!sysuiActive() || (locked() && age > 4000) || age > 60000)) setShade(false);
            }
            if (island != null) island.tick();
            h.postDelayed(this, 1000);
        }
    };

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (a == null) return;
            if (Intent.ACTION_BATTERY_CHANGED.equals(a)) { readBattery(i); return; }
            if (island == null) return;
            if (Intent.ACTION_SCREEN_OFF.equals(a)) { setShade(false); return; }
            switch (a) {
                case Intent.ACTION_SCREEN_ON:
                    setShade(false);
                    unlockMethod = 0;
                    island.setLock(0, 0);
                    island.applyConfig();
                    if (locked()) island.flashPage(IslandView.P_LOCK, 2200);
                    break;
                case Intent.ACTION_USER_PRESENT:
                    setShade(false);
                    island.setLock(1, unlockMethod);
                    island.applyConfig();
                    island.flashPage(IslandView.P_LOCK, 1700);
                    Sfx.play(cfg, Sfx.OK);
                    break;
                case Intent.ACTION_POWER_CONNECTED:
                case Intent.ACTION_POWER_DISCONNECTED:
                    charging = Intent.ACTION_POWER_CONNECTED.equals(a);
                    island.flashPage(IslandView.P_BATT, 2200);
                    Sfx.play(cfg, charging ? Sfx.ON : Sfx.OFF);
                    break;
                default: break;
            }
        }
    };

    private void readBattery(Intent i) {
        if (i == null) return;
        int lv = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (lv >= 0) batt = Math.round(lv * 100f / Math.max(1, sc));
        int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
    }

    // ------------------------------------------------------------ build / teardown

    private void teardown() {
        if (island != null) { try { wm.removeView(island); } catch (Throwable ignored) { } island = null; }
        if (mc != null) { try { mc.unregisterCallback(mcb); } catch (Throwable ignored) { } mc = null; }
    }

    private void build() {
        teardown();
        cfg = new AnimConfig(this);
        float d = getResources().getDisplayMetrics().density;
        if (cfg.islandOn) {
            island = new IslandView(this, cfg);
            ilp = new WindowManager.LayoutParams(island.windowW(), island.windowH(),
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
            ilp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            ilp.x = (int) (cfg.islandX * d);
            ilp.y = (int) (cfg.islandY * d);
            if (Build.VERSION.SDK_INT >= 28) {
                ilp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            try { wm.addView(island, ilp); } catch (Throwable t) { island = null; }
        }
        hookMedia();
    }

    void setIslandWindow(int w, int hh) {
        if (island == null || ilp == null) return;
        ilp.width = w;
        ilp.height = hh;
        try { wm.updateViewLayout(island, ilp); } catch (Throwable ignored) { }
    }

    // ------------------------------------------------------------------- media

    private final MediaController.Callback mcb = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata m) { pushMusic(); }
        @Override public void onPlaybackStateChanged(PlaybackState s) { ps = s; pushMusic(); }
    };

    private void hookMedia() {
        try {
            msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName cn = new ComponentName(this, HyperNotif.class);
            msm.removeOnActiveSessionsChangedListener(sessions);
            msm.addOnActiveSessionsChangedListener(sessions, cn);
            pick(msm.getActiveSessions(cn));
        } catch (Throwable ignored) { } // no Notification access yet
    }

    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = this::pick;

    private void pick(List<MediaController> l) {
        if (mc != null) { try { mc.unregisterCallback(mcb); } catch (Throwable ignored) { } }
        mc = null;
        if (l != null) {
            for (MediaController c : l) {
                mc = c;
                PlaybackState s = c.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) break;
            }
        }
        if (mc != null) { mc.registerCallback(mcb); ps = mc.getPlaybackState(); }
        pushMusic();
    }

    private void pushMusic() {
        if (island == null) return;
        if (mc == null) { island.setMusic("", "", "", false, null); island.setLyrics(null, 0); return; }
        MediaMetadata m = mc.getMetadata();
        String ti = m != null ? m.getString(MediaMetadata.METADATA_KEY_TITLE) : "";
        String ar = m != null ? m.getString(MediaMetadata.METADATA_KEY_ARTIST) : "";
        if ((ar == null || ar.isEmpty()) && m != null) ar = m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        dur = m != null ? m.getLong(MediaMetadata.METADATA_KEY_DURATION) : 0;
        String ap = "";
        try {
            PackageManager pm = getPackageManager();
            ap = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(mc.getPackageName(), 0)));
        } catch (Throwable ignored) { }
        boolean pl = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
        Bitmap art = null;
        if (m != null) {
            art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
            if (art != null && art.getWidth() > 160) art = Bitmap.createScaledBitmap(art, 128, 128 * art.getHeight() / art.getWidth(), true);
        }
        if (art == null && mc != null) art = appIcon(mc.getPackageName());
        island.setMusic(ti, ar, ap, pl, art);
        String key = ti + "|" + ar;
        if (ti != null && !ti.isEmpty() && !key.equals(lyricsKey)) {
            lyricsKey = key;
            if (cfg.lyrics) {
                island.setLyrics(null, 1);
                final String k = key;
                Lyrics.fetch(ti, ar, dur / 1000, d -> h.post(() -> {
                    if (k.equals(lyricsKey) && island != null) island.setLyrics(d, d == null ? 0 : 2);
                }));
            } else island.setLyrics(null, 0);
        }
    }

    long musicDur() { return dur; }

    long musicPos() {
        PlaybackState s = ps;
        if (s == null) return 0;
        long p = s.getPosition();
        if (s.getState() == PlaybackState.STATE_PLAYING) {
            p += (long) ((SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed());
        }
        return Math.max(0, p);
    }

    void music(int what) {
        if (mc == null) {
            Toast.makeText(this, "Turn on Notification access to control music", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            if (what < 0) mc.getTransportControls().skipToPrevious();
            else if (what > 0) mc.getTransportControls().skipToNext();
            else if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) mc.getTransportControls().pause();
            else mc.getTransportControls().play();
        } catch (Throwable ignored) { }
    }

    // ------------------------------------------------------------------- torch

    private final CameraManager.TorchCallback tc = new CameraManager.TorchCallback() {
        @Override public void onTorchModeChanged(String id, boolean on) {
            if (!id.equals(torchId)) return;
            boolean changed = torchOn != on;
            torchOn = on;
            if (changed && cfg != null) Sfx.play(cfg, on ? Sfx.ON : Sfx.OFF);
            if (island != null) island.tick();
        }
    };

    private void initTorch() {
        try {
            cam = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            for (String id : cam.getCameraIdList()) {
                CameraCharacteristics ch = cam.getCameraCharacteristics(id);
                Boolean fl = ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lens = ch.get(CameraCharacteristics.LENS_FACING);
                if (fl != null && fl && lens != null && lens == CameraCharacteristics.LENS_FACING_BACK) { torchId = id; break; }
            }
            cam.registerTorchCallback(tc, h);
        } catch (Throwable ignored) { }
    }

    void toggleTorch() {
        if (cam == null || torchId == null) return;
        try { cam.setTorchMode(torchId, !torchOn); } catch (Throwable ignored) { }
    }
}
