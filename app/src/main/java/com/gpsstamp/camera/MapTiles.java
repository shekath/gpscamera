package com.gpsstamp.camera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Downloads and stitches slippy-map tiles into a small square map centred on a coordinate. */
public final class MapTiles {
    private MapTiles() {}

    public static final String[] TYPES = {"Standard", "Satellite", "Terrain", "Hybrid"};
    private static final String UA = "GPSStampCamera/1.0 (Android; personal photo stamping)";

    public static String attribution(int type) {
        switch (type) {
            case 1: return "© Esri, Maxar";
            case 2: return "© OpenTopoMap, OSM";
            case 3: return "© Esri, OSM";
            default: return "© OpenStreetMap";
        }
    }

    private static String url(int type, int layer, int z, int x, int y) {
        switch (type) {
            case 1:
                return "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/" + z + "/" + y + "/" + x;
            case 2:
                return "https://tile.opentopomap.org/" + z + "/" + x + "/" + y + ".png";
            case 3:
                return layer == 0
                        ? "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/" + z + "/" + y + "/" + x
                        : "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/" + z + "/" + y + "/" + x;
            default:
                return "https://tile.openstreetmap.org/" + z + "/" + x + "/" + y + ".png";
        }
    }

    /**
     * Returns a size x size bitmap centred on lat/lon, or null when offline.
     * Blocking: call from a background thread.
     */
    public static Bitmap fetch(Context ctx, double lat, double lon, int zoom, int type, int size) {
        if (type == 2) zoom = Math.min(zoom, 17);
        int n = 1 << zoom;
        double latR = Math.toRadians(Math.max(-85.0511, Math.min(85.0511, lat)));
        double px = (lon + 180.0) / 360.0 * n * 256.0;
        double py = (1.0 - Math.log(Math.tan(latR) + 1.0 / Math.cos(latR)) / Math.PI) / 2.0 * n * 256.0;
        double left = px - size / 2.0, top = py - size / 2.0;
        int tx0 = (int) Math.floor(left / 256.0), tx1 = (int) Math.floor((left + size - 1) / 256.0);
        int ty0 = (int) Math.floor(top / 256.0), ty1 = (int) Math.floor((top + size - 1) / 256.0);

        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFFDDDDDD);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        int layers = type == 3 ? 2 : 1;
        int got = 0;
        for (int layer = 0; layer < layers; layer++) {
            for (int ty = ty0; ty <= ty1; ty++) {
                if (ty < 0 || ty >= n) continue;
                for (int tx = tx0; tx <= tx1; tx++) {
                    int wx = ((tx % n) + n) % n;
                    Bitmap tile = tile(ctx, type, layer, zoom, wx, ty);
                    if (tile == null) continue;
                    if (layer == 0) got++;
                    c.drawBitmap(tile, (float) (tx * 256 - left), (float) (ty * 256 - top), paint);
                    tile.recycle();
                }
            }
        }
        if (got == 0) {
            out.recycle();
            return null;
        }
        return out;
    }

    private static Bitmap tile(Context ctx, int type, int layer, int z, int x, int y) {
        File dir = new File(ctx.getCacheDir(), "tiles");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, type + "_" + layer + "_" + z + "_" + x + "_" + y);
        long maxAge = 14L * 24 * 3600 * 1000;
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < maxAge) {
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b != null) return b;
        }
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url(type, layer, z, x, y)).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(10000);
            con.setRequestProperty("User-Agent", UA);
            if (con.getResponseCode() != 200) return null;
            InputStream in = con.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
            in.close();
            byte[] bytes = bos.toByteArray();
            Bitmap b = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (b != null) {
                FileOutputStream fo = new FileOutputStream(f);
                fo.write(bytes);
                fo.close();
            }
            return b;
        } catch (Exception e) {
            return f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
        } finally {
            if (con != null) con.disconnect();
        }
    }
}
