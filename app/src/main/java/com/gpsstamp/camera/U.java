package com.gpsstamp.camera;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** Small UI helpers for code-built layouts. */
final class U {
    private U() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    /** Safe top inset from a display cutout (API 28+), read reflectively so the app still compiles against API 23. */
    static int cutoutTop(android.view.WindowInsets in) {
        try {
            Object c = android.view.WindowInsets.class.getMethod("getDisplayCutout").invoke(in);
            if (c == null) return 0;
            return (Integer) c.getClass().getMethod("getSafeInsetTop").invoke(c);
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Android 15+ draws apps edge-to-edge. Pads a screen's content so the navigation bar
     * (and, when top is true, the status bar / camera cutout) never cover it.
     */
    static void padForSystemBars(final android.view.View v, final boolean top) {
        final int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
        v.setOnApplyWindowInsetsListener(new android.view.View.OnApplyWindowInsetsListener() {
            @Override public android.view.WindowInsets onApplyWindowInsets(android.view.View view, android.view.WindowInsets in) {
                int it = top ? Math.max(in.getSystemWindowInsetTop(), cutoutTop(in)) : 0;
                view.setPadding(l + in.getSystemWindowInsetLeft(), t + it, r + in.getSystemWindowInsetRight(), b + in.getSystemWindowInsetBottom());
                return in;
            }
        });
        if (v instanceof android.view.ViewGroup) ((android.view.ViewGroup) v).setClipToPadding(false);
        v.requestApplyInsets();
    }

    /** Lays a full-screen (no action bar) window out behind the system bars on every Android version. */
    static void edgeToEdge(android.app.Activity a) {
        a.getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        a.getWindow().setNavigationBarColor(0x66000000);
    }

    static void openUrl(android.app.Activity a, String url) {
        try {
            a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)));
        } catch (Exception e) {
            android.widget.Toast.makeText(a, url, android.widget.Toast.LENGTH_LONG).show();
        }
    }

    /** Loads the logo used in the stamp's app tag. */
    static void initBrand(Context c) {
        if (StampRenderer.logo == null)
            StampRenderer.logo = android.graphics.BitmapFactory.decodeResource(c.getResources(), R.drawable.brand_logo);
    }

    static TextView chip(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(13);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7));
        t.setBackground(round(0x66000000, dp(c, 18)));
        return t;
    }
}
