package com.gpsstamp.camera;

import android.graphics.Bitmap;

/** Process-wide latest sensor state, shared between the camera screen and the template picker. */
public final class Live {
    private Live() {}
    public static final StampData data = new StampData();
    public static volatile Bitmap map;
}
