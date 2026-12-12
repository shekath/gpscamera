package com.gpsstamp.camera;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Saves JPEGs with GPS EXIF tags into Pictures/GPS Stamp Camera via MediaStore. */
public final class PhotoSaver {
    private PhotoSaver() {}

    public static final String FOLDER = "GPS Stamp Camera";

    public static Uri save(Context ctx, Bitmap bmp, StampData d, int quality, String suffix) throws Exception {
        String name = "GPS_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date(d.time)) + suffix + ".jpg";
        File tmp = new File(ctx.getCacheDir(), "pending_" + System.nanoTime() + ".jpg");
        FileOutputStream fo = new FileOutputStream(tmp);
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, fo);
        fo.close();
        writeExif(tmp, d);

        ContentResolver cr = ctx.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.ImageColumns.DATE_TAKEN, d.time);
        if (d.hasFix) {
            v.put(MediaStore.Images.ImageColumns.LATITUDE, d.lat);
            v.put(MediaStore.Images.ImageColumns.LONGITUDE, d.lon);
        }
        Uri uri;
        if (Build.VERSION.SDK_INT >= 29) {
            v.remove(MediaStore.Images.ImageColumns.LATITUDE);   // read-only on Android 10+
            v.remove(MediaStore.Images.ImageColumns.LONGITUDE);
            v.put("relative_path", Environment.DIRECTORY_PICTURES + "/" + FOLDER);
            v.put("is_pending", 1);
            uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IllegalStateException("MediaStore insert failed");
            copy(tmp, cr.openOutputStream(uri));
            ContentValues done = new ContentValues();
            done.put("is_pending", 0);
            cr.update(uri, done, null, null);
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), FOLDER);
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Cannot create " + dir);
            File out = new File(dir, name);
            copy(tmp, new FileOutputStream(out));
            v.put(MediaStore.MediaColumns.DATA, out.getAbsolutePath());
            v.put(MediaStore.MediaColumns.SIZE, out.length());
            uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) uri = Uri.fromFile(out);
        }
        tmp.delete();
        return uri;
    }

    /** Moves a finished recording into Movies/GPS Stamp Camera and returns its content Uri. */
    public static Uri saveVideo(Context ctx, File src, StampData d, long startTime) throws Exception {
        String name = "GPS_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date(startTime)) + ".mp4";
        ContentResolver cr = ctx.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
        v.put(MediaStore.Video.VideoColumns.DATE_TAKEN, startTime);
        Uri uri;
        if (Build.VERSION.SDK_INT >= 29) {
            v.put("relative_path", Environment.DIRECTORY_MOVIES + "/" + FOLDER);
            v.put("is_pending", 1);
            uri = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IllegalStateException("MediaStore insert failed");
            copy(src, cr.openOutputStream(uri));
            ContentValues done = new ContentValues();
            done.put("is_pending", 0);
            cr.update(uri, done, null, null);
        } else {
            if (d.hasFix) {
                v.put(MediaStore.Video.VideoColumns.LATITUDE, d.lat);
                v.put(MediaStore.Video.VideoColumns.LONGITUDE, d.lon);
            }
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), FOLDER);
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Cannot create " + dir);
            File out = new File(dir, name);
            copy(src, new FileOutputStream(out));
            v.put(MediaStore.MediaColumns.DATA, out.getAbsolutePath());
            v.put(MediaStore.MediaColumns.SIZE, out.length());
            uri = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) uri = Uri.fromFile(out);
        }
        src.delete();
        return uri;
    }

    private static void copy(File src, OutputStream os) throws Exception {
        if (os == null) throw new IllegalStateException("No output stream");
        InputStream in = new FileInputStream(src);
        byte[] buf = new byte[16384];
        int r;
        while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
        in.close();
        os.close();
    }

    private static void writeExif(File f, StampData d) {
        try {
            ExifInterface e = new ExifInterface(f.getAbsolutePath());
            e.setAttribute(ExifInterface.TAG_DATETIME,
                    new SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(new Date(d.time)));
            e.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER);
            e.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL);
            e.setAttribute(ExifInterface.TAG_ORIENTATION, String.valueOf(ExifInterface.ORIENTATION_NORMAL));
            if (d.hasFix) {
                e.setAttribute(ExifInterface.TAG_GPS_LATITUDE, dms(d.lat));
                e.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, d.lat >= 0 ? "N" : "S");
                e.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, dms(d.lon));
                e.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, d.lon >= 0 ? "E" : "W");
                if (d.hasAlt) {
                    e.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, Math.round(Math.abs(d.alt) * 100) + "/100");
                    e.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, d.alt >= 0 ? "0" : "1");
                }
                SimpleDateFormat ds = new SimpleDateFormat("yyyy:MM:dd", Locale.US);
                SimpleDateFormat ts = new SimpleDateFormat("HH:mm:ss", Locale.US);
                ds.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                ts.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                e.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, ds.format(new Date(d.time)));
                String[] hms = ts.format(new Date(d.time)).split(":");
                e.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, hms[0] + "/1," + hms[1] + "/1," + hms[2] + "/1");
            }
            e.saveAttributes();
        } catch (Exception ignored) {
        }
    }

    private static String dms(double v) {
        v = Math.abs(v);
        int deg = (int) v;
        double minF = (v - deg) * 60;
        int min = (int) minF;
        long sec = Math.round((minF - min) * 60 * 10000);
        return deg + "/1," + min + "/1," + sec + "/10000";
    }
}
