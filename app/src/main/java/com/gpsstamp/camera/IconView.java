package com.gpsstamp.camera;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Small stroke-drawn icons so the app needs no drawable assets. */
public final class IconView extends View {
    public static final int FLASH = 0, TIMER = 1, GRID = 2, SETTINGS = 3, SWITCH = 4, TEMPLATE = 5, GALLERY = 6;

    private final int type;
    private String badge = "";
    private boolean off;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);

    public IconView(Context c, int type) {
        super(c);
        this.type = type;
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        t.setColor(0xFFFFC107);
        t.setFakeBoldText(true);
        t.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
        setFocusable(true);
    }

    public void setBadge(String b) { badge = b == null ? "" : b; invalidate(); }
    public void setOff(boolean o) { off = o; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float s = Math.min(w, h) * 0.52f;
        float cx = w / 2f, cy = h / 2f;
        float l = cx - s / 2, tp = cy - s / 2, r = cx + s / 2, b = cy + s / 2;
        p.setStrokeWidth(s * 0.09f);
        p.setAlpha(isPressed() ? 140 : 255);
        Path path = new Path();
        switch (type) {
            case FLASH:
                path.moveTo(cx + s * 0.12f, tp);
                path.lineTo(cx - s * 0.28f, cy + s * 0.05f);
                path.lineTo(cx + s * 0.02f, cy + s * 0.05f);
                path.lineTo(cx - s * 0.12f, b);
                path.lineTo(cx + s * 0.28f, cy - s * 0.05f);
                path.lineTo(cx - s * 0.02f, cy - s * 0.05f);
                path.close();
                c.drawPath(path, p);
                break;
            case TIMER:
                c.drawCircle(cx, cy + s * 0.05f, s * 0.42f, p);
                c.drawLine(cx, cy + s * 0.05f, cx, cy - s * 0.2f, p);
                c.drawLine(cx - s * 0.12f, tp - s * 0.02f, cx + s * 0.12f, tp - s * 0.02f, p);
                break;
            case GRID:
                c.drawRect(l, tp, r, b, p);
                c.drawLine(l + s / 3, tp, l + s / 3, b, p);
                c.drawLine(l + 2 * s / 3, tp, l + 2 * s / 3, b, p);
                c.drawLine(l, tp + s / 3, r, tp + s / 3, p);
                c.drawLine(l, tp + 2 * s / 3, r, tp + 2 * s / 3, p);
                break;
            case SETTINGS:
                c.drawCircle(cx, cy, s * 0.17f, p);
                c.drawCircle(cx, cy, s * 0.36f, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    c.drawLine(cx + (float) Math.cos(a) * s * 0.36f, cy + (float) Math.sin(a) * s * 0.36f,
                            cx + (float) Math.cos(a) * s * 0.5f, cy + (float) Math.sin(a) * s * 0.5f, p);
                }
                break;
            case SWITCH: {
                RectF o = new RectF(l, tp, r, b);
                c.drawArc(o, 200, 130, false, p);
                c.drawArc(o, 20, 130, false, p);
                float ax = cx + (float) Math.cos(Math.toRadians(330)) * s / 2, ay = cy + (float) Math.sin(Math.toRadians(330)) * s / 2;
                c.drawLine(ax, ay, ax - s * 0.2f, ay - s * 0.02f, p);
                c.drawLine(ax, ay, ax + s * 0.02f, ay - s * 0.2f, p);
                float bx = cx + (float) Math.cos(Math.toRadians(150)) * s / 2, by = cy + (float) Math.sin(Math.toRadians(150)) * s / 2;
                c.drawLine(bx, by, bx + s * 0.2f, by + s * 0.02f, p);
                c.drawLine(bx, by, bx - s * 0.02f, by + s * 0.2f, p);
                break;
            }
            case TEMPLATE:
                c.drawRoundRect(new RectF(l, tp, r, b), s * 0.1f, s * 0.1f, p);
                c.drawLine(l, cy + s * 0.18f, r, cy + s * 0.18f, p);
                c.drawRect(l + s * 0.1f, cy + s * 0.28f, l + s * 0.3f, b - s * 0.08f, p);
                break;
            case GALLERY:
                c.drawRoundRect(new RectF(l, tp, r, b), s * 0.1f, s * 0.1f, p);
                path.moveTo(l, b - s * 0.2f);
                path.lineTo(l + s * 0.35f, cy);
                path.lineTo(l + s * 0.6f, b - s * 0.25f);
                path.lineTo(l + s * 0.75f, cy + s * 0.1f);
                path.lineTo(r, b - s * 0.15f);
                c.drawPath(path, p);
                break;
        }
        if (off) c.drawLine(l - s * 0.05f, tp - s * 0.05f, r + s * 0.05f, b + s * 0.05f, p);
        if (badge.length() > 0) {
            t.setTextSize(s * 0.42f);
            c.drawText(badge, r + s * 0.08f, b + s * 0.25f, t);
        }
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }
}
