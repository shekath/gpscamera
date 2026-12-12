package com.gpsstamp.camera;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Full-screen photo with share and delete. */
public class ViewerActivity extends Activity {
    private Uri uri;
    private ImageView image;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        uri = getIntent().getData();
        U.edgeToEdge(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(image, new FrameLayout.LayoutParams(-1, -1));
        final boolean video = GalleryActivity.isVideo(uri);
        if (video) {
            android.widget.VideoView vv = new android.widget.VideoView(this);
            android.widget.MediaController mc = new android.widget.MediaController(this);
            mc.setAnchorView(vv);
            vv.setMediaController(mc);
            vv.setVideoURI(uri);
            root.addView(vv, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            vv.start();
            image.setVisibility(View.GONE);
        }

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        bar.setBackgroundColor(0xAA000000);
        bar.setPadding(0, U.dp(this, 8), 0, U.dp(this, 8));
        bar.addView(button("Share", new View.OnClickListener() {
            @Override public void onClick(View v) { share(); }
        }));
        bar.addView(button("Delete", new View.OnClickListener() {
            @Override public void onClick(View v) { confirmDelete(); }
        }));
        bar.addView(button("Close", new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }));
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(bar, barLp);
        setContentView(root);
        U.padForSystemBars(root, true);

        if (video) return;
        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                final Bitmap bmp = GalleryActivity.load(ViewerActivity.this, uri, 2048);
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (bmp == null) {
                            Toast.makeText(ViewerActivity.this, "Could not open photo", Toast.LENGTH_SHORT).show();
                            finish();
                        } else image.setImageBitmap(bmp);
                    }
                });
            }
        }).start();
    }

    private View button(String label, View.OnClickListener l) {
        TextView t = U.chip(this, label);
        t.setTextSize(15);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = lp.rightMargin = U.dp(this, 10);
        t.setLayoutParams(lp);
        t.setBackground(U.round(0x33FFFFFF, U.dp(this, 18)));
        return t;
    }

    private void share() {
        share(this, uri);
    }

    /** Opens the system share sheet (WhatsApp, Gmail, Drive, …) for a photo or video. */
    static void share(Activity a, Uri uri) {
        boolean video = GalleryActivity.isVideo(uri);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(video ? "video/mp4" : "image/jpeg");
        i.putExtra(Intent.EXTRA_STREAM, uri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        a.startActivity(Intent.createChooser(i, video ? "Share video" : "Share photo"));
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setMessage((GalleryActivity.isVideo(uri) ? "Delete this video" : "Delete this photo") + " from your phone?")
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            int n = getContentResolver().delete(uri, null, null);
                            Toast.makeText(ViewerActivity.this, n > 0 ? "Deleted" : "Could not delete", Toast.LENGTH_SHORT).show();
                            if (n > 0) finish();
                        } catch (SecurityException e) {
                            Toast.makeText(ViewerActivity.this,
                                    "Android only lets the Gallery app delete this photo (it was saved before a reinstall).",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
