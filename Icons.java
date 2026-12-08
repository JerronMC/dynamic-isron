package com.dynamicisron.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Vector icons drawn in code (no emoji, no image files). s = half size in px. */
final class Icons {
    static final int NOTE = 0, TIMER = 1, CLOCK = 2, TORCH = 3, FACE = 4, BATT = 5, BELL = 6, CALL = 7, NAV = 8,
            DOWNLOAD = 9, CALENDAR = 10, CHECK = 11, ISLAND = 12, GLASS = 13, WAVE = 14, SOUND = 15, GEAR = 16,
            LOCK = 17, BOLT = 18, LIST = 19, PLAY = 20, FINGER = 21, HELP = 22;
    private static final Path P = new Path();
    private static final RectF R = new RectF();

    private Icons() { }

    static void draw(Canvas c, int type, float cx, float cy, float s, int color, Paint p) {
        int oldColor = p.getColor();
        Paint.Style oldStyle = p.getStyle();
        float oldW = p.getStrokeWidth();
        p.setColor(color);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, s * 0.17f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        c.save();
        c.translate(cx, cy);
        c.scale(s, s);
        p.setStrokeWidth(p.getStrokeWidth() / s);
        P.reset();
        switch (type) {
            case NOTE:
                p.setStyle(Paint.Style.FILL);
                R.set(-0.8f, 0.25f, -0.1f, 0.8f);
                c.drawOval(R, p);
                p.setStyle(Paint.Style.STROKE);
                P.moveTo(-0.12f, 0.55f); P.lineTo(-0.12f, -0.8f);
                P.cubicTo(0.2f, -0.55f, 0.75f, -0.55f, 0.65f, -0.05f);
                c.drawPath(P, p);
                break;
            case TIMER:
                c.drawCircle(0, 0.15f, 0.7f, p);
                c.drawLine(-0.2f, -0.8f, 0.2f, -0.8f, p);
                c.drawLine(0, -0.8f, 0, -0.55f, p);
                c.drawLine(0, 0.15f, 0.3f, -0.15f, p);
                break;
            case CLOCK:
                c.drawCircle(0, 0, 0.85f, p);
                c.drawLine(0, 0, 0, -0.5f, p);
                c.drawLine(0, 0, 0.35f, 0.22f, p);
                break;
            case TORCH:
                P.moveTo(-0.55f, -0.85f); P.lineTo(0.55f, -0.85f); P.lineTo(0.3f, -0.4f); P.lineTo(-0.3f, -0.4f); P.close();
                c.drawPath(P, p);
                R.set(-0.3f, -0.4f, 0.3f, 0.9f);
                c.drawRoundRect(R, 0.2f, 0.2f, p);
                c.drawLine(0, -0.1f, 0, 0.15f, p);
                break;
            case FACE:
                for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
                    P.reset();
                    P.moveTo(sx * 0.35f, sy * 0.85f); P.lineTo(sx * 0.85f, sy * 0.85f); P.lineTo(sx * 0.85f, sy * 0.35f);
                    c.drawPath(P, p);
                }
                c.drawLine(-0.3f, -0.3f, -0.3f, -0.1f, p);
                c.drawLine(0.3f, -0.3f, 0.3f, -0.1f, p);
                R.set(-0.32f, 0.0f, 0.32f, 0.45f);
                c.drawArc(R, 20, 140, false, p);
                break;
            case BATT:
                R.set(-0.9f, -0.42f, 0.65f, 0.42f);
                c.drawRoundRect(R, 0.2f, 0.2f, p);
                p.setStyle(Paint.Style.FILL);
                R.set(0.72f, -0.15f, 0.92f, 0.15f);
                c.drawRoundRect(R, 0.08f, 0.08f, p);
                R.set(-0.68f, -0.2f, 0.1f, 0.2f);
                c.drawRoundRect(R, 0.08f, 0.08f, p);
                break;
            case BELL:
                P.moveTo(-0.75f, 0.5f); P.quadTo(-0.55f, 0.35f, -0.55f, -0.1f);
                P.cubicTo(-0.55f, -0.95f, 0.55f, -0.95f, 0.55f, -0.1f);
                P.quadTo(0.55f, 0.35f, 0.75f, 0.5f); P.close();
                c.drawPath(P, p);
                c.drawLine(-0.2f, 0.82f, 0.2f, 0.82f, p);
                break;
            case CALL:
                P.moveTo(-0.6f, -0.65f); P.quadTo(-0.7f, 0.7f, 0.65f, 0.65f);
                p.setStrokeWidth(0.42f);
                c.drawPath(P, p);
                break;
            case NAV:
                p.setStyle(Paint.Style.FILL);
                P.moveTo(0, -0.9f); P.lineTo(0.65f, 0.8f); P.lineTo(0, 0.4f); P.lineTo(-0.65f, 0.8f); P.close();
                c.drawPath(P, p);
                break;
            case DOWNLOAD:
                c.drawLine(0, -0.8f, 0, 0.35f, p);
                P.moveTo(-0.45f, -0.1f); P.lineTo(0, 0.4f); P.lineTo(0.45f, -0.1f);
                c.drawPath(P, p);
                c.drawLine(-0.75f, 0.85f, 0.75f, 0.85f, p);
                break;
            case CALENDAR:
                R.set(-0.8f, -0.6f, 0.8f, 0.85f);
                c.drawRoundRect(R, 0.2f, 0.2f, p);
                c.drawLine(-0.8f, -0.15f, 0.8f, -0.15f, p);
                c.drawLine(-0.4f, -0.85f, -0.4f, -0.4f, p);
                c.drawLine(0.4f, -0.85f, 0.4f, -0.4f, p);
                break;
            case CHECK:
                P.moveTo(-0.7f, 0.05f); P.lineTo(-0.2f, 0.55f); P.lineTo(0.75f, -0.5f);
                c.drawPath(P, p);
                break;
            case ISLAND:
                R.set(-0.9f, -0.4f, 0.9f, 0.4f);
                c.drawRoundRect(R, 0.4f, 0.4f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(0, 0, 0.14f, p);
                break;
            case GLASS:
                P.moveTo(0, -0.9f);
                P.cubicTo(0.95f, 0.1f, 0.6f, 0.9f, 0, 0.9f);
                P.cubicTo(-0.6f, 0.9f, -0.95f, 0.1f, 0, -0.9f);
                c.drawPath(P, p);
                c.drawLine(-0.25f, 0.2f, -0.25f, 0.5f, p);
                break;
            case WAVE:
                P.moveTo(-0.9f, 0.1f);
                P.cubicTo(-0.55f, -0.9f, -0.25f, -0.9f, 0, 0.1f);
                P.cubicTo(0.25f, 1.0f, 0.55f, 1.0f, 0.9f, -0.1f);
                c.drawPath(P, p);
                break;
            case SOUND:
                p.setStyle(Paint.Style.FILL);
                P.moveTo(-0.85f, -0.25f); P.lineTo(-0.45f, -0.25f); P.lineTo(0.05f, -0.7f);
                P.lineTo(0.05f, 0.7f); P.lineTo(-0.45f, 0.25f); P.lineTo(-0.85f, 0.25f); P.close();
                c.drawPath(P, p);
                p.setStyle(Paint.Style.STROKE);
                R.set(-0.2f, -0.4f, 0.6f, 0.4f);
                c.drawArc(R, -50, 100, false, p);
                R.set(-0.35f, -0.7f, 0.9f, 0.7f);
                c.drawArc(R, -50, 100, false, p);
                break;
            case GEAR:
                c.drawCircle(0, 0, 0.32f, p);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    c.drawLine((float) Math.cos(a) * 0.58f, (float) Math.sin(a) * 0.58f,
                            (float) Math.cos(a) * 0.88f, (float) Math.sin(a) * 0.88f, p);
                }
                break;
            case LOCK:
                R.set(-0.65f, -0.1f, 0.65f, 0.85f);
                c.drawRoundRect(R, 0.2f, 0.2f, p);
                R.set(-0.4f, -0.85f, 0.4f, 0.2f);
                c.drawArc(R, 180, 180, false, p);
                break;
            case BOLT:
                p.setStyle(Paint.Style.FILL);
                P.moveTo(0.2f, -0.95f); P.lineTo(-0.6f, 0.15f); P.lineTo(-0.05f, 0.15f);
                P.lineTo(-0.2f, 0.95f); P.lineTo(0.6f, -0.2f); P.lineTo(0.05f, -0.2f); P.close();
                c.drawPath(P, p);
                break;
            case LIST:
                for (int i = -1; i <= 1; i++) {
                    c.drawLine(-0.3f, i * 0.55f, 0.85f, i * 0.55f, p);
                    c.drawLine(-0.85f, i * 0.55f, -0.75f, i * 0.55f, p);
                }
                break;
            case FINGER: { // fingerprint: concentric arcs
                float[] r = {0.25f, 0.5f, 0.75f, 1.0f};
                for (int k = 0; k < r.length; k++) {
                    R.set(-r[k], -r[k], r[k], r[k]);
                    c.drawArc(R, 200f + k * 6f, 250f - k * 10f, false, p);
                }
                c.drawLine(0f, 0.05f, 0f, 0.55f, p);
                break;
            }
            case HELP:
                R.set(-0.9f, -0.9f, 0.9f, 0.9f);
                c.drawOval(R, p);
                P.moveTo(-0.3f, -0.3f); P.cubicTo(-0.3f, -0.75f, 0.4f, -0.75f, 0.4f, -0.3f);
                P.cubicTo(0.4f, 0.05f, 0f, 0.1f, 0f, 0.4f);
                c.drawPath(P, p);
                c.drawPoint(0f, 0.65f, p);
                break;
            default: // PLAY
                p.setStyle(Paint.Style.FILL);
                P.moveTo(-0.5f, -0.75f); P.lineTo(0.8f, 0f); P.lineTo(-0.5f, 0.75f); P.close();
                c.drawPath(P, p);
        }
        c.restore();
        p.setStyle(oldStyle);
        p.setColor(oldColor);
        p.setStrokeWidth(oldW);
    }
}
