package com.dynamicisron.app;

import android.app.Notification;
import android.content.pm.PackageManager;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Lets the island see music sessions, pop notifications and auto-detect live activities (calls, navigation, downloads, events...). */
public class HyperNotif extends NotificationListenerService {
    @Override public void onListenerConnected() {
        super.onListenerConnected();
        HyperService.refresh();
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) for (StatusBarNotification s : all) handle(s, false);
        } catch (Throwable ignored) { }
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) { handle(sbn, true); }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        HyperService s = HyperService.inst;
        if (s != null && sbn != null) s.liveRemove(sbn.getKey());
    }

    private void handle(StatusBarNotification sbn, boolean popup) {
        HyperService s = HyperService.inst;
        if (s == null || s.island == null || sbn == null) return;
        if (getPackageName().equals(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        String cat = n.category == null ? "" : n.category;
        if (Notification.CATEGORY_TRANSPORT.equals(cat)) return; // music is handled by the media session
        CharSequence ti = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence tx = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        if (ti == null && tx == null) return;
        String app = sbn.getPackageName();
        try {
            PackageManager pm = getPackageManager();
            app = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(sbn.getPackageName(), 0)));
        } catch (Exception ignored) { }

        int max = n.extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0);
        int cur = n.extras.getInt(Notification.EXTRA_PROGRESS, 0);
        boolean ongoing = (n.flags & Notification.FLAG_ONGOING_EVENT) != 0;
        String kind = null;
        if (Notification.CATEGORY_CALL.equals(cat)) kind = "Call";
        else if (Notification.CATEGORY_NAVIGATION.equals(cat)) kind = "Navigation";
        else if (Notification.CATEGORY_ALARM.equals(cat)) kind = "Alarm";
        else if (Notification.CATEGORY_EVENT.equals(cat) || Notification.CATEGORY_REMINDER.equals(cat)) kind = "Event";
        else if (Notification.CATEGORY_PROGRESS.equals(cat) || (ongoing && max > 0)) kind = "Progress";
        else if (ongoing && n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)) kind = "Timer";

        if (kind != null && s.cfg().autoLive) {
            HyperService.Live l = new HyperService.Live();
            l.key = sbn.getKey();
            l.app = app;
            l.kind = kind;
            l.title = ti != null ? ti.toString() : app;
            l.text = tx != null ? tx.toString() : "";
            l.icon = s.appIcon(sbn.getPackageName());
            l.progress = max > 0 ? Math.max(0f, Math.min(1f, cur / (float) max)) : -1f;
            s.liveSet(l);
            return;
        }
        if (!popup) return;
        if ((s.cfg().islandFeat & AnimConfig.F_NOTIF) == 0) return;
        if ((n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_GROUP_SUMMARY)) != 0) return;
        s.island.notif(app + (ti != null ? "  \u2022  " + ti : ""), tx != null ? tx.toString() : "", s.appIcon(sbn.getPackageName()));
        Sfx.play(s.cfg(), Sfx.TICK);
    }
}
