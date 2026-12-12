package com.gpsstamp.camera;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Grid of photos taken with the app (Pictures/GPS Stamp Camera). */
public class GalleryActivity extends Activity {
    private final List<Uri> photos = new ArrayList<>();
    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LruCache<Uri, Bitmap> cache = new LruCache<Uri, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(Uri k, Bitmap v) { return v.getByteCount(); }
    };
    private GridView grid;
    private TextView empty;
    private Adapter adapter;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        grid = new GridView(this);
        grid.setNumColumns(3);
        int gap = U.dp(this, 3);
        grid.setHorizontalSpacing(gap);
        grid.setVerticalSpacing(gap);
        grid.setPadding(gap, gap, gap, gap);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        adapter = new Adapter();
        grid.setAdapter(adapter);
        root.addView(grid);
        empty = new TextView(this);
        empty.setText("No photos or videos yet.\nWhat you capture appears here.");
        empty.setTextColor(0xFF9AA4AE);
        empty.setGravity(Gravity.CENTER);
        empty.setTextSize(16);
        root.addView(empty, new android.widget.FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        U.padForSystemBars(root, false);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                startActivity(new Intent(GalleryActivity.this, ViewerActivity.class).setData(photos.get(pos)));
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        io.execute(new Runnable() {
            @Override public void run() {
                final List<Uri> list = queryPhotos(GalleryActivity.this);
                ui.post(new Runnable() {
                    @Override public void run() {
                        photos.clear();
                        photos.addAll(list);
                        adapter.notifyDataSetChanged();
                        empty.setVisibility(photos.isEmpty() ? View.VISIBLE : View.GONE);
                        setTitle(getString(R.string.title_gallery) + " (" + photos.size() + ")");
                    }
                });
            }
        });
    }

    /** Photos and videos taken with the app, newest first. */
    public static List<Uri> queryPhotos(Context c) {
        final List<Uri> uris = new ArrayList<>();
        final List<Long> dates = new ArrayList<>();
        query(c, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, uris, dates);
        query(c, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, uris, dates);
        Integer[] idx = new Integer[uris.size()];
        for (int i = 0; i < idx.length; i++) idx[i] = i;
        java.util.Arrays.sort(idx, new java.util.Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) { return Long.compare(dates.get(b), dates.get(a)); }
        });
        List<Uri> out = new ArrayList<>();
        for (Integer i : idx) out.add(uris.get(i));
        return out;
    }

    private static void query(Context c, Uri base, List<Uri> uris, List<Long> dates) {
        String sel;
        String[] args;
        if (Build.VERSION.SDK_INT >= 29) {
            sel = "relative_path LIKE ?";
            args = new String[]{"%" + PhotoSaver.FOLDER + "%"};
        } else {
            sel = MediaStore.MediaColumns.DATA + " LIKE ?";
            args = new String[]{"%/" + PhotoSaver.FOLDER + "/%"};
        }
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(base,
                    new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED}, sel, args, null);
            if (cur != null) while (cur.moveToNext()) {
                uris.add(ContentUris.withAppendedId(base, cur.getLong(0)));
                dates.add(cur.getLong(1) * 1000 + (cur.getLong(0) % 1000));
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }
    }

    public static boolean isVideo(Uri uri) {
        String p = uri.getPath();
        return p != null && p.contains("/video/");
    }

    public static Bitmap loadThumb(Context c, Uri uri, int size) {
        if (!isVideo(uri)) return load(c, uri, size);
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try {
            r.setDataSource(c, uri);
            Bitmap f = r.getFrameAtTime(0);
            if (f == null) return null;
            float k = (float) size / Math.max(f.getWidth(), f.getHeight());
            if (k >= 1f) return f;
            Bitmap s = Bitmap.createScaledBitmap(f, Math.max(1, Math.round(f.getWidth() * k)), Math.max(1, Math.round(f.getHeight() * k)), true);
            f.recycle();
            return s;
        } catch (Exception e) {
            return null;
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }

    /** Decodes with subsampling so the longest edge is roughly maxEdge. */
    public static Bitmap load(Context c, Uri uri, int maxEdge) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = c.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            int s = 1;
            while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxEdge) s *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = s;
            in = c.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            in.close();
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return photos.size(); }
        @Override public Object getItem(int i) { return photos.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int pos, View convert, ViewGroup parent) {
            final android.widget.FrameLayout cellView;
            final ImageView iv;
            final TextView badge;
            if (convert instanceof android.widget.FrameLayout) {
                cellView = (android.widget.FrameLayout) convert;
                iv = (ImageView) cellView.getChildAt(0);
                badge = (TextView) cellView.getChildAt(1);
            } else {
                cellView = new android.widget.FrameLayout(GalleryActivity.this);
                iv = new ImageView(GalleryActivity.this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackgroundColor(0xFF22262B);
                cellView.addView(iv, new android.widget.FrameLayout.LayoutParams(-1, -1));
                badge = U.chip(GalleryActivity.this, "\u25B6");
                badge.setTextSize(12);
                android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
                blp.setMargins(0, 0, U.dp(GalleryActivity.this, 6), U.dp(GalleryActivity.this, 6));
                cellView.addView(badge, blp);
            }
            int cell = (grid.getWidth() > 0 ? grid.getWidth() : getResources().getDisplayMetrics().widthPixels) / 3;
            cellView.setLayoutParams(new GridView.LayoutParams(-1, cell));
            final Uri uri = photos.get(pos);
            badge.setVisibility(isVideo(uri) ? View.VISIBLE : View.GONE);
            iv.setTag(uri);
            Bitmap cached = cache.get(uri);
            if (cached != null) {
                iv.setImageBitmap(cached);
                return cellView;
            }
            iv.setImageBitmap(null);
            io.execute(new Runnable() {
                @Override public void run() {
                    final Bitmap b = loadThumb(GalleryActivity.this, uri, 300);
                    if (b == null) return;
                    cache.put(uri, b);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (uri.equals(iv.getTag())) iv.setImageBitmap(b);
                        }
                    });
                }
            });
            return cellView;
        }
    }
}
