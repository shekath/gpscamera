package com.gpsstamp.camera;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Draws the live stamp, composition grid and timer countdown on top of the camera preview. */
public final class OverlayView extends View {
    private final Prefs prefs;
    private int countdown;
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float focusX = -1, focusY = -1;
    private long focusAt;

    public OverlayView(Context c, Prefs p) {
        super(c);
        prefs = p;
        grid.setColor(0x88FFFFFF);
        big.setColor(0xFFFFFFFF);
        big.setTextAlign(Paint.Align.CENTER);
        big.setFakeBoldText(true);
        big.setShadowLayer(12, 0, 4, 0xAA000000);
    }

    public void setCountdown(int s) { countdown = s; invalidate(); }

    public void showFocus(float x, float y) {
        focusX = x; focusY = y; focusAt = System.currentTimeMillis();
        invalidate();
        postInvalidateDelayed(900);
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (prefs.getBool(Prefs.GRID, false)) {
            grid.setStrokeWidth(Math.max(1f, w / 400f));
            c.drawLine(w / 3f, 0, w / 3f, h, grid);
            c.drawLine(2 * w / 3f, 0, 2 * w / 3f, h, grid);
            c.drawLine(0, h / 3f, w, h / 3f, grid);
            c.drawLine(0, 2 * h / 3f, w, 2 * h / 3f, grid);
        }
        StampData d;
        synchronized (Live.data) {
            d = Live.data.copy();
        }
        d.time = System.currentTimeMillis();
        StampRenderer.draw(c, w, h, d, prefs, Live.map);

        if (focusX >= 0 && System.currentTimeMillis() - focusAt < 800) {
            Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
            f.setStyle(Paint.Style.STROKE);
            f.setStrokeWidth(w / 220f);
            f.setColor(0xFFFFC107);
            c.drawCircle(focusX, focusY, w / 10f, f);
        }
        if (countdown > 0) {
            big.setTextSize(w / 3.2f);
            c.drawText(String.valueOf(countdown), w / 2f, h / 2f + big.getTextSize() / 3f, big);
        }
    }
}
