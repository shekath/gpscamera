package com.gpsstamp.camera;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.hardware.Camera;
import android.location.LocationManager;
import android.media.ExifInterface;
import android.media.MediaRecorder;
import android.graphics.SurfaceTexture;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.view.ScaleGestureDetector;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Main screen: camera preview with the live GPS stamp, capture and quick controls. */
@SuppressWarnings("deprecation")
public class CameraActivity extends Activity implements SurfaceHolder.Callback, LocationTracker.Listener {

    private static final int REQ_PERMS = 1;
    private static final int REQ_AUDIO = 2;
    private static final int[] TIMERS = {0, 3, 5, 10};
    private static final String[] FLASH_MODES = {
            Camera.Parameters.FLASH_MODE_OFF, Camera.Parameters.FLASH_MODE_AUTO, Camera.Parameters.FLASH_MODE_ON
    };
    private static final String[] FLASH_BADGES = {"", "A", ""};

    private Prefs prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private FrameLayout previewHolder;
    private SurfaceView surface;
    private OverlayView overlay;
    private TextView status, templateChip;
    private IconView flashBtn, timerBtn, gridBtn;
    private ImageView galleryThumb;
    private View shutter;

    private Camera camera;
    private int cameraId = -1;
    private boolean surfaceReady, busy;
    private LocationTracker tracker;
    private OrientationEventListener orientationListener;
    private int deviceOrientation;
    private Uri lastPhoto;

    // Video mode
    private static final String[] MODE_NAMES = {"SHARE PHOTO", "PHOTO", "VIDEO"};
    private final TextView[] modeTabs = new TextView[3];
    private TextView recChip;
    private VideoPipeline pipeline;
    private SurfaceTexture pipelineTexture;
    private MediaRecorder recorder;
    private File recFile;
    private boolean recording;
    private long recStart;
    private StampData recData;
    private int encW, encH;
    private final Runnable recTicker = new Runnable() {
        @Override public void run() {
            if (!recording) return;
            long s = (System.currentTimeMillis() - recStart) / 1000;
            recChip.setText(String.format(Locale.US, "\u25CF REC  %02d:%02d", s / 60, s % 60));
            pushVideoOverlay();
            ui.postDelayed(this, 1000);
        }
    };
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            overlay.invalidate();
            ui.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.initBrand(this);
        prefs = new Prefs(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        U.edgeToEdge(this);
        buildUi();
        tracker = new LocationTracker(this, this);
        orientationListener = new OrientationEventListener(this) {
            @Override public void onOrientationChanged(int o) {
                if (o == ORIENTATION_UNKNOWN) return;
                deviceOrientation = ((o + 45) / 90 * 90) % 360;
            }
        };
        if (prefs.getBool(KEY_DISCLOSURE, false)) requestMissingPermissions();
        else showDisclosure();
    }

    private static final String KEY_DISCLOSURE = "disclosure_accepted_v1";

    /** Prominent disclosure shown before any runtime permission request (Google Play User Data policy). */
    private void showDisclosure() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("How GPS Stamp Camera uses your data")
                .setMessage("• Camera: to take the photos and videos you stamp.\n\n"
                        + "• Location (while the app is open): to print your coordinates, address and map on your photos. "
                        + "Your coordinates are sent to the map tile and weather services to download the map and weather "
                        + "for that spot, and to your phone's address lookup service. They are not stored by us.\n\n"
                        + "• Microphone: only to record sound in Video mode.\n\n"
                        + "Photos and videos stay on your phone unless you share them. No account or login is needed.")
                .setCancelable(false)
                .setPositiveButton("Continue", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        prefs.put(KEY_DISCLOSURE, true);
                        requestMissingPermissions();
                    }
                })
                .setNeutralButton("Privacy policy", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        U.openUrl(CameraActivity.this, getString(R.string.privacy_url));
                        showDisclosure();
                    }
                })
                .show();
    }

    // ---------------------------------------------------------------- layout

    private void buildUi() {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int topH = U.dp(this, 56);
        int[] size = previewSize(sw, sh);
        int pw = size[0], ph = size[1];

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        final LinearLayout colF = col;
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets in) {
                int t = Math.max(in.getSystemWindowInsetTop(), U.cutoutTop(in));
                int b = in.getSystemWindowInsetBottom();
                colF.setPadding(in.getSystemWindowInsetLeft(), t, in.getSystemWindowInsetRight(), b);
                int[] s = previewSize(v.getWidth() > 0 ? v.getWidth() : getResources().getDisplayMetrics().widthPixels,
                        (v.getHeight() > 0 ? v.getHeight() : getResources().getDisplayMetrics().heightPixels) - t - b);
                ViewGroup.LayoutParams lp = previewHolder.getLayoutParams();
                if (lp != null && (lp.width != s[0] || lp.height != s[1])) {
                    lp.width = s[0];
                    lp.height = s[1];
                    previewHolder.setLayoutParams(lp);
                }
                return in;
            }
        });

        // Top bar
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(U.dp(this, 4), 0, U.dp(this, 4), 0);
        flashBtn = icon(IconView.FLASH, top);
        timerBtn = icon(IconView.TIMER, top);
        gridBtn = icon(IconView.GRID, top);
        status = new TextView(this);
        status.setTextColor(0xFFFFFFFF);
        status.setTextSize(12);
        status.setGravity(Gravity.CENTER);
        status.setSingleLine(true);
        top.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));
        IconView settings = icon(IconView.SETTINGS, top);
        col.addView(top, new LinearLayout.LayoutParams(-1, topH));

        // Preview
        previewHolder = new FrameLayout(this);
        surface = new SurfaceView(this);
        surface.getHolder().addCallback(this);
        previewHolder.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        overlay = new OverlayView(this, prefs);
        previewHolder.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        recChip = U.chip(this, "");
        recChip.setBackground(U.round(0xCCD32F2F, U.dp(this, 18)));
        recChip.setVisibility(View.GONE);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        rlp.topMargin = U.dp(this, 10);
        previewHolder.addView(recChip, rlp);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(pw, ph);
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(previewHolder, plp);
        setupGestures();

        // Bottom controls
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setGravity(Gravity.CENTER);
        templateChip = U.chip(this, "");
        templateChip.setBackground(U.round(0x33FFFFFF, U.dp(this, 18)));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.bottomMargin = U.dp(this, 10);
        bottom.addView(templateChip, tlp);

        LinearLayout modes = new LinearLayout(this);
        modes.setGravity(Gravity.CENTER);
        for (int i = 0; i < MODE_NAMES.length; i++) {
            final int m = i;
            TextView t = new TextView(this);
            t.setText(MODE_NAMES[i]);
            t.setTextSize(13);
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setGravity(Gravity.CENTER);
            t.setPadding(U.dp(this, 12), U.dp(this, 6), U.dp(this, 12), U.dp(this, 6));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { setMode(m); }
            });
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, -2);
            mlp.leftMargin = mlp.rightMargin = U.dp(this, 4);
            modes.addView(t, mlp);
            modeTabs[i] = t;
        }
        LinearLayout.LayoutParams mblp = new LinearLayout.LayoutParams(-2, -2);
        mblp.bottomMargin = U.dp(this, 8);
        bottom.addView(modes, mblp);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        galleryThumb = new ImageView(this);
        galleryThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        galleryThumb.setBackground(U.round(0xFF2A2F36, U.dp(this, 10)));
        galleryThumb.setClipToOutline(true);
        int thumb = U.dp(this, 52);
        controls.addView(wrapCenter(galleryThumb, thumb), new LinearLayout.LayoutParams(0, U.dp(this, 80), 1f));
        shutter = new ShutterView(this);
        controls.addView(shutter, new LinearLayout.LayoutParams(U.dp(this, 80), U.dp(this, 80)));
        IconView switchBtn = new IconView(this, IconView.SWITCH);
        controls.addView(wrapCenter(switchBtn, U.dp(this, 52)), new LinearLayout.LayoutParams(0, U.dp(this, 80), 1f));
        bottom.addView(controls, new LinearLayout.LayoutParams(-1, -2));
        col.addView(bottom, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        flashBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.put(Prefs.FLASH, (prefs.getInt(Prefs.FLASH, 0) + 1) % FLASH_MODES.length);
                applyFlash();
                refreshButtons();
            }
        });
        timerBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.put(Prefs.TIMER, (prefs.getInt(Prefs.TIMER, 0) + 1) % TIMERS.length);
                refreshButtons();
                int t = TIMERS[prefs.getInt(Prefs.TIMER, 0)];
                Toast.makeText(CameraActivity.this, t == 0 ? "Timer off" : "Timer " + t + " s", Toast.LENGTH_SHORT).show();
            }
        });
        gridBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.put(Prefs.GRID, !prefs.getBool(Prefs.GRID, false));
                refreshButtons();
                overlay.invalidate();
            }
        });
        settings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (recording) return;
                startActivity(new Intent(CameraActivity.this, SettingsActivity.class));
            }
        });
        templateChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (recording) return;
                startActivity(new Intent(CameraActivity.this, TemplatesActivity.class));
            }
        });
        galleryThumb.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (recording) return;
                startActivity(new Intent(CameraActivity.this, GalleryActivity.class));
            }
        });
        shutter.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { capture(); }
        });
        switchBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Camera.getNumberOfCameras() < 2 || recording) return;
                prefs.put(Prefs.FACING, prefs.getInt(Prefs.FACING, Camera.CameraInfo.CAMERA_FACING_BACK)
                        == Camera.CameraInfo.CAMERA_FACING_BACK ? Camera.CameraInfo.CAMERA_FACING_FRONT : Camera.CameraInfo.CAMERA_FACING_BACK);
                closeCamera();
                openCamera();
            }
        });
        refreshButtons();
    }

    /** Largest 3:4 preview that leaves room for the top bar and the bottom controls. */
    private int[] previewSize(int availW, int availH) {
        int topH = U.dp(this, 56);
        int minBottom = U.dp(this, 196);
        int pw = availW, ph = availW * 4 / 3;
        if (topH + ph + minBottom > availH) {
            ph = Math.max(U.dp(this, 200), availH - topH - minBottom);
            pw = ph * 3 / 4;
        }
        return new int[]{pw, ph};
    }

    private IconView icon(int type, LinearLayout parent) {
        IconView v = new IconView(this, type);
        parent.addView(v, new LinearLayout.LayoutParams(U.dp(this, 48), U.dp(this, 48)));
        return v;
    }

    private View wrapCenter(View v, int size) {
        FrameLayout f = new FrameLayout(this);
        f.addView(v, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        return f;
    }

    private void refreshButtons() {
        int f = prefs.getInt(Prefs.FLASH, 0);
        flashBtn.setOff(f == 0);
        flashBtn.setBadge(FLASH_BADGES[f]);
        int t = TIMERS[prefs.getInt(Prefs.TIMER, 0)];
        timerBtn.setBadge(t == 0 ? "" : String.valueOf(t));
        gridBtn.setAlpha(prefs.getBool(Prefs.GRID, false) ? 1f : 0.55f);
        templateChip.setText("▦  " + StampRenderer.NAMES[prefs.template()] + "  ▸");
        int mode = prefs.mode();
        for (int i = 0; i < modeTabs.length; i++) {
            boolean sel = i == mode;
            modeTabs[i].setTextColor(sel ? 0xFF111111 : 0xFFFFFFFF);
            modeTabs[i].setBackground(sel ? U.round(0xFFFFC107, U.dp(this, 6)) : null);
            modeTabs[i].setAlpha(recording && !sel ? 0.35f : 1f);
        }
        shutter.invalidate();
    }

    private void setupGestures() {
        final ScaleGestureDetector scale = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                if (camera == null) return false;
                try {
                    Camera.Parameters ps = camera.getParameters();
                    if (!ps.isZoomSupported()) return false;
                    int max = ps.getMaxZoom();
                    int z = ps.getZoom();
                    float f = d.getScaleFactor();
                    int nz = Math.max(0, Math.min(max, Math.round(z + (f - 1f) * max * 0.9f)));
                    if (nz != z) {
                        ps.setZoom(nz);
                        camera.setParameters(ps);
                    }
                } catch (RuntimeException ignored) {
                }
                return true;
            }
        });
        final GestureDetector gest = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapUp(MotionEvent e) {
                focusAt(e.getX(), e.getY());
                return true;
            }

            @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (Math.abs(vx) > Math.abs(vy) * 1.5f && Math.abs(vx) > 800) {
                    int n = StampRenderer.NAMES.length;
                    int t = (prefs.template() + (vx < 0 ? 1 : n - 1)) % n;
                    prefs.put(Prefs.TEMPLATE, t);
                    refreshButtons();
                    overlay.invalidate();
                    return true;
                }
                return false;
            }
        });
        previewHolder.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                scale.onTouchEvent(e);
                if (!scale.isInProgress()) gest.onTouchEvent(e);
                return true;
            }
        });
    }

    private void focusAt(float x, float y) {
        if (camera == null) return;
        overlay.showFocus(x, y);
        try {
            Camera.Parameters ps = camera.getParameters();
            if (ps.getMaxNumFocusAreas() > 0) {
                // View coords -> camera sensor coords (-1000..1000), accounting for display rotation.
                float nx = x / previewHolder.getWidth() * 2000f - 1000f;
                float ny = y / previewHolder.getHeight() * 2000f - 1000f;
                Matrix m = new Matrix();
                m.postRotate(-displayOrientation());
                float[] pt = {nx, ny};
                m.mapPoints(pt);
                if (isFront()) pt[0] = -pt[0];
                int cx = clamp((int) pt[0], -900, 900), cy = clamp((int) pt[1], -900, 900);
                List<Camera.Area> areas = new ArrayList<>();
                areas.add(new Camera.Area(new android.graphics.Rect(cx - 100, cy - 100, cx + 100, cy + 100), 1000));
                ps.setFocusAreas(areas);
                if (ps.getMaxNumMeteringAreas() > 0) ps.setMeteringAreas(areas);
                if (ps.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_AUTO))
                    ps.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);
                camera.setParameters(ps);
            }
            camera.cancelAutoFocus();
            camera.autoFocus(null);
        } catch (RuntimeException ignored) {
        }
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    // ---------------------------------------------------------------- lifecycle

    @Override protected void onResume() {
        super.onResume();
        refreshButtons();
        if (orientationListener.canDetectOrientation()) orientationListener.enable();
        if (has(Manifest.permission.CAMERA) && surfaceReady) openCamera();
        if (hasLocation()) {
            tracker.start();
            tracker.refreshExtras(false);
        }
        updateStatus();
        overlay.invalidate();
        ui.post(ticker);
        loadLastThumb();
    }

    @Override protected void onPause() {
        super.onPause();
        ui.removeCallbacks(ticker);
        if (recording) stopRecording();
        orientationListener.disable();
        tracker.stop();
        closeCamera();
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (event.getRepeatCount() == 0) capture();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override public void onStampDataChanged() {
        updateStatus();
        overlay.invalidate();
    }

    private void updateStatus() {
        if (!hasLocation()) {
            status.setText("Location permission needed");
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        boolean enabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        StampData d = Live.data;
        if (!enabled) status.setText("⚠ Turn on location");
        else if (!d.hasFix) status.setText("📡 Searching GPS…");
        else status.setText(String.format(Locale.US, "📍 GPS %s", Formats.accuracy(d.accuracy, prefs.imperial())));
    }

    // ---------------------------------------------------------------- permissions

    private boolean has(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasLocation() {
        return has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    private void requestMissingPermissions() {
        List<String> need = new ArrayList<>();
        if (!has(Manifest.permission.CAMERA)) need.add(Manifest.permission.CAMERA);
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION)) {
            need.add(Manifest.permission.ACCESS_FINE_LOCATION);
            need.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT < 29 && !has(Manifest.permission.WRITE_EXTERNAL_STORAGE))
            need.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        if (prefs.mode() == Prefs.MODE_VIDEO && prefs.recordAudio() && !has(Manifest.permission.RECORD_AUDIO))
            need.add(Manifest.permission.RECORD_AUDIO);
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), REQ_PERMS);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code != REQ_PERMS) return;
        if (!has(Manifest.permission.CAMERA)) {
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Camera permission needed")
                    .setMessage("GPS Stamp Camera needs the camera to take photos. You can allow it in App settings.")
                    .setPositiveButton("App settings", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", getPackageName(), null)));
                        }
                    })
                    .setNegativeButton("Close", null)
                    .show();
        } else if (surfaceReady) {
            openCamera();
        }
        if (hasLocation()) {
            tracker.stop();
            tracker.start();
        }
        updateStatus();
    }

    // ---------------------------------------------------------------- camera

    @Override public void surfaceCreated(SurfaceHolder h) {
        surfaceReady = true;
        if (has(Manifest.permission.CAMERA)) openCamera();
    }

    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) {
        if (pipeline != null) pipeline.setDisplaySize(w, hh);
    }

    @Override public void surfaceDestroyed(SurfaceHolder h) {
        surfaceReady = false;
        if (recording) stopRecording();
        closeCamera();
        releasePipeline();
    }

    private boolean isFront() {
        if (cameraId < 0) return false;
        Camera.CameraInfo info = new Camera.CameraInfo();
        Camera.getCameraInfo(cameraId, info);
        return info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT;
    }

    private void openCamera() {
        if (camera != null) return;
        int want = prefs.getInt(Prefs.FACING, Camera.CameraInfo.CAMERA_FACING_BACK);
        int n = Camera.getNumberOfCameras();
        cameraId = -1;
        Camera.CameraInfo info = new Camera.CameraInfo();
        for (int i = 0; i < n; i++) {
            Camera.getCameraInfo(i, info);
            if (info.facing == want) { cameraId = i; break; }
        }
        if (cameraId < 0 && n > 0) cameraId = 0;
        if (cameraId < 0) return;
        try {
            camera = Camera.open(cameraId);
            Camera.Parameters ps = camera.getParameters();
            boolean video = prefs.mode() == Prefs.MODE_VIDEO;
            Camera.Size pic = choosePictureSize(ps.getSupportedPictureSizes());
            if (pic != null) ps.setPictureSize(pic.width, pic.height);
            Camera.Size prev = choosePreviewSize(ps.getSupportedPreviewSizes(), pic, video ? 1280 : 1920);
            if (prev != null) ps.setPreviewSize(prev.width, prev.height);
            List<String> fm = ps.getSupportedFocusModes();
            if (video && fm != null && fm.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO))
                ps.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
            else if (fm != null && fm.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                ps.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            ps.setJpegQuality(95);
            camera.setParameters(ps);
            applyFlash();
            camera.setDisplayOrientation(displayOrientation());
            if (video) {
                // In video mode frames go through OpenGL so the stamp can be burned into the recording.
                if (pipeline == null) {
                    pipeline = new VideoPipeline();
                    pipelineTexture = pipeline.start(surface.getHolder().getSurface(),
                            Math.max(1, surface.getWidth()), Math.max(1, surface.getHeight()));
                }
                if (prev != null) pipelineTexture.setDefaultBufferSize(prev.width, prev.height);
                camera.setPreviewTexture(pipelineTexture);
            } else {
                camera.setPreviewDisplay(surface.getHolder());
            }
            camera.startPreview();
        } catch (Exception e) {
            closeCamera();
            Toast.makeText(this, "Could not open camera: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void closeCamera() {
        if (camera != null) {
            try {
                camera.stopPreview();
            } catch (Exception ignored) {
            }
            camera.release();
            camera = null;
        }
    }

    private void applyFlash() {
        if (camera == null) return;
        try {
            Camera.Parameters ps = camera.getParameters();
            List<String> modes = ps.getSupportedFlashModes();
            String m = FLASH_MODES[prefs.getInt(Prefs.FLASH, 0)];
            if (prefs.mode() == Prefs.MODE_VIDEO)
                m = m.equals(Camera.Parameters.FLASH_MODE_OFF) ? m : Camera.Parameters.FLASH_MODE_TORCH;
            if (modes != null && modes.contains(m)) {
                ps.setFlashMode(m);
                camera.setParameters(ps);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private int displayOrientation() {
        Camera.CameraInfo info = new Camera.CameraInfo();
        Camera.getCameraInfo(cameraId, info);
        if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) return (360 - info.orientation % 360) % 360;
        return info.orientation % 360;
    }

    private int jpegRotation() {
        Camera.CameraInfo info = new Camera.CameraInfo();
        Camera.getCameraInfo(cameraId, info);
        if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT)
            return (info.orientation - deviceOrientation + 360) % 360;
        return (info.orientation + deviceOrientation) % 360;
    }

    /** Largest 4:3 size up to ~13 MP (keeps the bitmap within memory for stamping). */
    private static Camera.Size choosePictureSize(List<Camera.Size> sizes) {
        Camera.Size best = null, any = null;
        for (Camera.Size s : sizes) {
            long area = (long) s.width * s.height;
            if (area > 13_000_000L) continue;
            if (any == null || area > (long) any.width * any.height) any = s;
            if (Math.abs((float) s.width / s.height - 4f / 3f) < 0.02f
                    && (best == null || area > (long) best.width * best.height)) best = s;
        }
        if (best != null) return best;
        if (any != null) return any;
        return sizes.isEmpty() ? null : sizes.get(0);
    }

    private static Camera.Size choosePreviewSize(List<Camera.Size> sizes, Camera.Size pic, int maxWidth) {
        float target = pic != null ? (float) pic.width / pic.height : 4f / 3f;
        Camera.Size best = null;
        for (Camera.Size s : sizes) {
            if (Math.abs((float) s.width / s.height - target) > 0.03f) continue;
            if (s.width > maxWidth) continue;
            if (best == null || s.width > best.width) best = s;
        }
        if (best == null && !sizes.isEmpty()) best = sizes.get(0);
        return best;
    }

    // ---------------------------------------------------------------- capture

    private void capture() {
        if (prefs.mode() == Prefs.MODE_VIDEO && recording) {
            stopRecording();
            return;
        }
        if (camera == null || busy) return;
        busy = true;
        final int t = TIMERS[prefs.getInt(Prefs.TIMER, 0)];
        if (t == 0) {
            if (prefs.mode() == Prefs.MODE_VIDEO) startRecording();
            else takePicture();
            return;
        }
        final int[] left = {t};
        overlay.setCountdown(left[0]);
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                left[0]--;
                overlay.setCountdown(left[0]);
                if (left[0] > 0) ui.postDelayed(this, 1000);
                else if (prefs.mode() == Prefs.MODE_VIDEO) startRecording();
                else takePicture();
            }
        }, 1000);
    }

    private void takePicture() {
        if (camera == null) {
            busy = false;
            return;
        }
        try {
            Camera.Parameters ps = camera.getParameters();
            ps.setRotation(jpegRotation());
            camera.setParameters(ps);
            camera.takePicture(new Camera.ShutterCallback() {
                @Override public void onShutter() {
                    shutter.animate().scaleX(0.85f).scaleY(0.85f).setDuration(80).withEndAction(new Runnable() {
                        @Override public void run() { shutter.animate().scaleX(1f).scaleY(1f).setDuration(120); }
                    });
                }
            }, null, new Camera.PictureCallback() {
                @Override public void onPictureTaken(byte[] data, Camera cam) {
                    final StampData snap;
                    synchronized (Live.data) {
                        snap = Live.data.copy();
                    }
                    snap.time = System.currentTimeMillis();
                    final Bitmap map = Live.map;
                    try {
                        cam.startPreview();
                    } catch (RuntimeException ignored) {
                    }
                    busy = false;
                    process(data, snap, map);
                }
            });
        } catch (RuntimeException e) {
            busy = false;
            Toast.makeText(this, "Capture failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void process(final byte[] jpeg, final StampData d, final Bitmap map) {
        final Prefs p = prefs;
        final boolean shareAfter = p.mode() == Prefs.MODE_SHARE;
        worker.execute(new Runnable() {
            @Override public void run() {
                try {
                    File tmp = new File(getCacheDir(), "capture.jpg");
                    FileOutputStream fo = new FileOutputStream(tmp);
                    fo.write(jpeg);
                    fo.close();
                    int rot = 0;
                    try {
                        int o = new ExifInterface(tmp.getAbsolutePath())
                                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                        if (o == ExifInterface.ORIENTATION_ROTATE_90) rot = 90;
                        else if (o == ExifInterface.ORIENTATION_ROTATE_180) rot = 180;
                        else if (o == ExifInterface.ORIENTATION_ROTATE_270) rot = 270;
                    } catch (Exception ignored) {
                    }
                    tmp.delete();

                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, o);
                    int sample = 1;
                    while (Math.max(o.outWidth, o.outHeight) / sample > 4096) sample *= 2;
                    o = new BitmapFactory.Options();
                    o.inSampleSize = sample;
                    Bitmap src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, o);
                    if (src == null) throw new IllegalStateException("Could not decode photo");

                    Matrix m = new Matrix();
                    m.postRotate(rot);
                    RectF r = new RectF(0, 0, src.getWidth(), src.getHeight());
                    m.mapRect(r);
                    m.postTranslate(-r.left, -r.top);
                    int w = Math.round(r.width()), h = Math.round(r.height());
                    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(out);
                    c.drawBitmap(src, m, new Paint(Paint.FILTER_BITMAP_FLAG));
                    src.recycle();

                    if (p.saveOriginal()) PhotoSaver.save(CameraActivity.this, out, d, p.jpegQuality(), "_original");
                    StampRenderer.draw(c, w, h, d, p, map);
                    final Uri uri = PhotoSaver.save(CameraActivity.this, out, d, p.jpegQuality(), "");
                    int tw = 200, th = Math.max(1, 200 * h / w);
                    final Bitmap thumb = Bitmap.createScaledBitmap(out, tw, th, true);
                    out.recycle();
                    ui.post(new Runnable() {
                        @Override public void run() {
                            lastPhoto = uri;
                            galleryThumb.setImageBitmap(thumb);
                            if (shareAfter) ViewerActivity.share(CameraActivity.this, uri);
                            else Toast.makeText(CameraActivity.this, "Saved to Pictures/" + PhotoSaver.FOLDER, Toast.LENGTH_SHORT).show();
                        }
                    });
                } catch (final Throwable e) {
                    ui.post(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(CameraActivity.this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        });
    }

    // ---------------------------------------------------------------- modes & video

    private void setMode(int m) {
        if (recording || busy || m == prefs.mode()) return;
        boolean wasVideo = prefs.mode() == Prefs.MODE_VIDEO;
        prefs.put(Prefs.MODE, m);
        boolean isVideo = m == Prefs.MODE_VIDEO;
        if (isVideo && prefs.recordAudio() && !has(Manifest.permission.RECORD_AUDIO))
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
        if (wasVideo != isVideo && camera != null) {
            closeCamera();
            if (!isVideo) releasePipeline();
            openCamera();
        } else {
            applyFlash();
        }
        refreshButtons();
        if (m == Prefs.MODE_SHARE)
            Toast.makeText(this, "Share Photo: the share menu opens right after each photo", Toast.LENGTH_SHORT).show();
        else if (isVideo)
            Toast.makeText(this, "Video: the GPS stamp is recorded into the video", Toast.LENGTH_SHORT).show();
    }

    private void releasePipeline() {
        if (pipeline != null) {
            pipeline.release();
            pipeline = null;
            pipelineTexture = null;
        }
    }

    private void startRecording() {
        busy = false;
        if (camera == null || pipeline == null || recording) return;
        boolean high = prefs.highVideo();
        encW = high ? 1080 : 720;
        encH = high ? 1440 : 960;
        boolean audio = prefs.recordAudio() && has(Manifest.permission.RECORD_AUDIO);
        recFile = new File(getCacheDir(), "recording_" + System.currentTimeMillis() + ".mp4");
        try {
            try {
                recorder = newRecorder(audio);
            } catch (Exception e) {
                if (!audio) throw e;
                recorder = newRecorder(false);   // microphone busy or unsupported: record without sound
                Toast.makeText(this, "Recording without sound", Toast.LENGTH_SHORT).show();
            }
            synchronized (Live.data) {
                recData = Live.data.copy();
            }
            recStart = System.currentTimeMillis();
            recData.time = recStart;
            recording = true;
            pushVideoOverlay();
            pipeline.setEncoder(recorder.getSurface(), encW, encH);
            recorder.start();
        } catch (Exception e) {
            recording = false;
            if (recorder != null) {
                recorder.release();
                recorder = null;
            }
            if (pipeline != null) pipeline.clearEncoder();
            recFile.delete();
            Toast.makeText(this, "Could not start video: " + e.getMessage(), Toast.LENGTH_LONG).show();
            refreshButtons();
            return;
        }
        recChip.setVisibility(View.VISIBLE);
        ui.post(recTicker);
        refreshButtons();
    }

    private MediaRecorder newRecorder(boolean audio) throws Exception {
        MediaRecorder r = new MediaRecorder();
        try {
            if (audio) r.setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
            r.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setOutputFile(recFile.getAbsolutePath());
            r.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            r.setVideoSize(encW, encH);
            r.setVideoFrameRate(30);
            r.setVideoEncodingBitRate(encW * encH > 1_000_000 ? 12_000_000 : 6_000_000);
            if (audio) {
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                r.setAudioSamplingRate(44100);
                r.setAudioEncodingBitRate(128000);
                r.setAudioChannels(1);
            }
            if (hasLocation() && Live.data.hasFix) r.setLocation((float) Live.data.lat, (float) Live.data.lon);
            r.prepare();
            return r;
        } catch (Exception e) {
            r.release();
            throw e;
        }
    }

    private void stopRecording() {
        if (!recording) return;
        recording = false;
        ui.removeCallbacks(recTicker);
        recChip.setVisibility(View.GONE);
        if (pipeline != null) pipeline.clearEncoder();
        boolean ok = true;
        try {
            recorder.stop();
        } catch (RuntimeException e) {
            ok = false;   // stopped before any frame was written
        }
        recorder.release();
        recorder = null;
        refreshButtons();
        final File f = recFile;
        if (!ok) {
            f.delete();
            Toast.makeText(this, "Video too short", Toast.LENGTH_SHORT).show();
            return;
        }
        final StampData d = recData;
        final long start = recStart;
        Toast.makeText(this, "Saving video…", Toast.LENGTH_SHORT).show();
        worker.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Uri uri = PhotoSaver.saveVideo(CameraActivity.this, f, d, start);
                    final Bitmap thumb = GalleryActivity.loadThumb(CameraActivity.this, uri, 200);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            lastPhoto = uri;
                            if (thumb != null) galleryThumb.setImageBitmap(thumb);
                            if (isFinishing()) return;
                            new android.app.AlertDialog.Builder(CameraActivity.this)
                                    .setTitle("Video saved")
                                    .setMessage("Saved to Movies/" + PhotoSaver.FOLDER + " with the GPS stamp.")
                                    .setPositiveButton("Share", new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface di, int w) {
                                            ViewerActivity.share(CameraActivity.this, uri);
                                        }
                                    })
                                    .setNeutralButton("Play", new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface di, int w) {
                                            startActivity(new Intent(CameraActivity.this, ViewerActivity.class).setData(uri));
                                        }
                                    })
                                    .setNegativeButton("OK", null)
                                    .show();
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(CameraActivity.this, "Video save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        });
    }

    /** Renders the stamp at encoder size (time updates every second) and hands it to the GL pipeline. */
    private void pushVideoOverlay() {
        if (pipeline == null || encW == 0) return;
        StampData d;
        synchronized (Live.data) {
            d = Live.data.copy();
        }
        d.time = System.currentTimeMillis();
        Bitmap b = Bitmap.createBitmap(encW, encH, Bitmap.Config.ARGB_8888);
        StampRenderer.draw(new Canvas(b), encW, encH, d, prefs, Live.map);
        pipeline.setOverlay(b);
    }

    private void loadLastThumb() {
        worker.execute(new Runnable() {
            @Override public void run() {
                List<Uri> photos = GalleryActivity.queryPhotos(CameraActivity.this);
                final Bitmap b = photos.isEmpty() ? null : GalleryActivity.loadThumb(CameraActivity.this, photos.get(0), 200);
                ui.post(new Runnable() {
                    @Override public void run() {
                        galleryThumb.setImageBitmap(b);
                    }
                });
            }
        });
    }

    /** Round shutter: white for Photo, yellow for Share Photo, red for Video, red square while recording. */
    private final class ShutterView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        ShutterView(android.content.Context c) {
            super(c);
            setClickable(true);
        }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) * 0.92f;
            int mode = prefs.mode();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(r * 0.1f);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(cx, cy, r * 0.94f, p);
            p.setStyle(Paint.Style.FILL);
            int fill = mode == Prefs.MODE_VIDEO ? 0xFFE53935 : mode == Prefs.MODE_SHARE ? 0xFFFFC107 : 0xFFFFFFFF;
            if (isPressed()) fill = (fill & 0x00FFFFFF) | 0xB0000000;
            p.setColor(fill);
            if (recording) {
                float h = r * 0.38f;
                c.drawRoundRect(new RectF(cx - h, cy - h, cx + h, cy + h), r * 0.1f, r * 0.1f, p);
            } else {
                c.drawCircle(cx, cy, r * 0.76f, p);
            }
            if (mode == Prefs.MODE_SHARE && !recording) {
                // small share glyph
                p.setColor(0xFF111111);
                float k = r * 0.16f;
                c.drawCircle(cx + k * 1.2f, cy - k * 1.1f, k * 0.5f, p);
                c.drawCircle(cx + k * 1.2f, cy + k * 1.1f, k * 0.5f, p);
                c.drawCircle(cx - k * 1.2f, cy, k * 0.5f, p);
                p.setStrokeWidth(k * 0.35f);
                c.drawLine(cx - k * 1.2f, cy, cx + k * 1.2f, cy - k * 1.1f, p);
                c.drawLine(cx - k * 1.2f, cy, cx + k * 1.2f, cy + k * 1.1f, p);
            }
        }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
    }
}
