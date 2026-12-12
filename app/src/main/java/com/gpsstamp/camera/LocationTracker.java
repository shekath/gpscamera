package com.gpsstamp.camera;

import android.annotation.SuppressLint;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** GPS + network location, reverse geocoding, map tiles, weather and compass heading, all written into {@link Live}. */
public final class LocationTracker implements LocationListener, SensorEventListener {

    public interface Listener { void onStampDataChanged(); }

    private final Context ctx;
    private final Prefs prefs;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private LocationManager lm;
    private SensorManager sm;
    private Location best;
    private Location geocodedAt, mapAt, weatherAt;
    private long weatherTime;
    private int mapKey = -1;
    private boolean geocoding, mapping, weathering;
    private float smoothHeading = Float.NaN;
    private long lastHeadingPost;

    public LocationTracker(Context c, Listener l) {
        ctx = c.getApplicationContext();
        prefs = new Prefs(ctx);
        listener = l;
    }

    @SuppressLint("MissingPermission")
    public void start() {
        lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        try {
            for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
                if (lm.getAllProviders().contains(p)) {
                    Location last = lm.getLastKnownLocation(p);
                    if (last != null) consider(last);
                    lm.requestLocationUpdates(p, 1500, 1f, this, Looper.getMainLooper());
                }
            }
        } catch (SecurityException ignored) {
        }
        sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        Sensor rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rv != null) sm.registerListener(this, rv, SensorManager.SENSOR_DELAY_UI);
        refreshExtras(true);
    }

    public void stop() {
        if (lm != null) lm.removeUpdates(this);
        if (sm != null) sm.unregisterListener(this);
    }

    /** Re-fetch map/weather after a settings change. */
    public void refreshExtras(boolean force) {
        if (best == null) return;
        maybeMap(force);
        maybeWeather(force);
    }

    private void consider(Location l) {
        if (best == null || isBetter(l, best)) {
            best = l;
            synchronized (Live.data) {
                StampData d = Live.data;
                d.hasFix = true;
                d.lat = l.getLatitude();
                d.lon = l.getLongitude();
                d.hasAlt = l.hasAltitude();
                d.alt = l.getAltitude();
                d.accuracy = l.hasAccuracy() ? l.getAccuracy() : -1f;
            }
            maybeGeocode();
            maybeMap(false);
            maybeWeather(false);
            post();
        }
    }

    private static boolean isBetter(Location l, Location cur) {
        long dt = l.getTime() - cur.getTime();
        if (dt > 20000) return true;
        if (dt < -20000) return false;
        float da = l.getAccuracy() - cur.getAccuracy();
        if (da <= 0) return true;
        return dt > 0 && da < 30 && l.getProvider().equals(cur.getProvider());
    }

    private void maybeGeocode() {
        if (geocoding || !Geocoder.isPresent()) return;
        if (geocodedAt != null && geocodedAt.distanceTo(best) < 25) return;
        final Location at = best;
        geocoding = true;
        io.execute(new Runnable() {
            @Override public void run() {
                String place = null, address = null;
                try {
                    List<Address> list = new Geocoder(ctx, Locale.getDefault()).getFromLocation(at.getLatitude(), at.getLongitude(), 1);
                    if (list != null && !list.isEmpty()) {
                        Address a = list.get(0);
                        StringBuilder sb = new StringBuilder();
                        String city = a.getLocality() != null ? a.getLocality() : a.getSubAdminArea();
                        append(sb, city);
                        append(sb, a.getAdminArea());
                        append(sb, a.getCountryName());
                        place = sb.toString();
                        address = a.getMaxAddressLineIndex() >= 0 ? a.getAddressLine(0) : place;
                    }
                } catch (Exception ignored) {
                }
                final String fp = place, fa = address;
                main.post(new Runnable() {
                    @Override public void run() {
                        geocoding = false;
                        if (fp != null) {
                            geocodedAt = at;
                            synchronized (Live.data) {
                                Live.data.place = fp;
                                Live.data.address = fa != null ? fa : "";
                            }
                            post();
                        }
                    }
                });
            }
        });
    }

    private static void append(StringBuilder sb, String s) {
        if (s == null || s.length() == 0) return;
        if (sb.indexOf(s) >= 0) return;
        if (sb.length() > 0) sb.append(", ");
        sb.append(s);
    }

    private void maybeMap(boolean force) {
        if (!prefs.showMap() || mapping || best == null) return;
        final int type = prefs.mapType(), zoom = prefs.mapZoom();
        int key = type * 100 + zoom;
        if (!force && key == mapKey && mapAt != null && mapAt.distanceTo(best) < 30 && Live.map != null) return;
        final Location at = best;
        mapping = true;
        io.execute(new Runnable() {
            @Override public void run() {
                final android.graphics.Bitmap b = MapTiles.fetch(ctx, at.getLatitude(), at.getLongitude(), zoom, type, 512);
                main.post(new Runnable() {
                    @Override public void run() {
                        mapping = false;
                        if (b != null) {
                            Live.map = b;
                            mapAt = at;
                            mapKey = type * 100 + zoom;
                            post();
                        }
                    }
                });
            }
        });
    }

    private void maybeWeather(boolean force) {
        if (!prefs.showWeather() || weathering || best == null) return;
        boolean stale = System.currentTimeMillis() - weatherTime > 15 * 60 * 1000;
        if (!force && !stale && weatherAt != null && weatherAt.distanceTo(best) < 3000) return;
        final Location at = best;
        weathering = true;
        io.execute(new Runnable() {
            @Override public void run() {
                final boolean ok = Weather.fetch(at.getLatitude(), at.getLongitude(), Live.data);
                main.post(new Runnable() {
                    @Override public void run() {
                        weathering = false;
                        if (ok) {
                            weatherAt = at;
                            weatherTime = System.currentTimeMillis();
                            post();
                        }
                    }
                });
            }
        });
    }

    private void post() {
        if (listener != null) listener.onStampDataChanged();
    }

    // LocationListener
    @Override public void onLocationChanged(Location location) { consider(location); }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {}

    // SensorEventListener
    private final float[] rot = new float[9];
    private final float[] ori = new float[3];

    @Override public void onSensorChanged(SensorEvent e) {
        SensorManager.getRotationMatrixFromVector(rot, e.values);
        SensorManager.getOrientation(rot, ori);
        float az = (float) Math.toDegrees(ori[0]);
        az = (az + 360) % 360;
        if (Float.isNaN(smoothHeading)) smoothHeading = az;
        else {
            float diff = ((az - smoothHeading + 540) % 360) - 180;
            smoothHeading = (smoothHeading + diff * 0.15f + 360) % 360;
        }
        synchronized (Live.data) { Live.data.heading = smoothHeading; }
        long now = System.currentTimeMillis();
        if (now - lastHeadingPost > 250) {
            lastHeadingPost = now;
            post();
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
