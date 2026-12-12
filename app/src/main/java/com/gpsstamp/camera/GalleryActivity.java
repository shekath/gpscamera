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
        empty.setText("No photos yet.\nPhotos you take appear here.");
        empty.setTextColor(0xFF9AA4AE);
        empty.setGravity(Gravity.CENTER);
        empty.setTextSize(16);
        root.addView(empty, new android.widget.FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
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

    /** Newest first. */
    public static List<Uri> queryPhotos(Context c) {
        List<Uri> out = new ArrayList<>();
        Uri base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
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
            cur = c.getContentResolver().query(base, new String[]{MediaStore.MediaColumns._ID}, sel, args,
                    MediaStore.MediaColumns.DATE_ADDED + " DESC, " + MediaStore.MediaColumns._ID + " DESC");
            if (cur != null) while (cur.moveToNext()) out.add(ContentUris.withAppendedId(base, cur.getLong(0)));
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    public static Bitmap loadThumb(Context c, Uri uri, int size) {
        return load(c, uri, size);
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
            final ImageView iv;
            if (convert instanceof ImageView) iv = (ImageView) convert;
            else {
                iv = new ImageView(GalleryActivity.this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackgroundColor(0xFF22262B);
            }
            int cell = (grid.getWidth() > 0 ? grid.getWidth() : getResources().getDisplayMetrics().widthPixels) / 3;
            iv.setLayoutParams(new GridView.LayoutParams(-1, cell));
            final Uri uri = photos.get(pos);
            iv.setTag(uri);
            Bitmap cached = cache.get(uri);
            if (cached != null) {
                iv.setImageBitmap(cached);
                return iv;
            }
            iv.setImageBitmap(null);
            io.execute(new Runnable() {
                @Override public void run() {
                    final Bitmap b = load(GalleryActivity.this, uri, 300);
                    if (b == null) return;
                    cache.put(uri, b);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (uri.equals(iv.getTag())) iv.setImageBitmap(b);
                        }
                    });
                }
            });
            return iv;
        }
    }
}
