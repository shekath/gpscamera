package com.gpsstamp.camera;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Coordinate, date and unit formatting. */
public final class Formats {
    private Formats() {}

    public static final String[] COORD_FORMATS = {
            "Decimal (12.971599°)", "DMS (12°58'17.8\"N)", "Degrees + minutes (12°58.296'N)", "UTM (43P 774426E 1435493N)"
    };
    public static final String[] DATE_FORMATS = {
            "dd/MM/yyyy", "MM/dd/yyyy", "yyyy-MM-dd", "dd MMM yyyy", "EEE, dd MMM yyyy", "dd.MM.yyyy"
    };

    public static String lat(double v, int fmt) {
        return axis(v, fmt, v >= 0 ? "N" : "S");
    }

    public static String lon(double v, int fmt) {
        return axis(v, fmt, v >= 0 ? "E" : "W");
    }

    private static String axis(double v, int fmt, String hemi) {
        double a = Math.abs(v);
        switch (fmt) {
            case 1: {
                int deg = (int) a;
                double minF = (a - deg) * 60.0;
                int min = (int) minF;
                double sec = (minF - min) * 60.0;
                if (sec >= 59.95) { sec = 0; min++; }
                if (min >= 60) { min = 0; deg++; }
                return String.format(Locale.US, "%d°%02d'%04.1f\"%s", deg, min, sec, hemi);
            }
            case 2: {
                int deg = (int) a;
                double min = (a - deg) * 60.0;
                return String.format(Locale.US, "%d°%06.3f'%s", deg, min, hemi);
            }
            default:
                return String.format(Locale.US, "%.6f°", v);
        }
    }

    /** One-line coordinate string according to the chosen format. */
    public static String coords(StampData d, int fmt) {
        if (!d.hasFix) return "Waiting for GPS…";
        if (fmt == 3) return utm(d.lat, d.lon);
        if (fmt == 0) return "Lat " + lat(d.lat, 0) + "  Long " + lon(d.lon, 0);
        return lat(d.lat, fmt) + "  " + lon(d.lon, fmt);
    }

    public static String coordsShort(StampData d, int fmt) {
        if (!d.hasFix) return "--";
        if (fmt == 3) return utm(d.lat, d.lon);
        if (fmt == 0) return String.format(Locale.US, "%.6f, %.6f", d.lat, d.lon);
        return lat(d.lat, fmt) + " " + lon(d.lon, fmt);
    }

    public static String date(long t, int fmtIndex) {
        String p = DATE_FORMATS[Math.max(0, Math.min(DATE_FORMATS.length - 1, fmtIndex))];
        return new SimpleDateFormat(p, Locale.getDefault()).format(new Date(t));
    }

    public static String time(long t, boolean h24) {
        return new SimpleDateFormat(h24 ? "HH:mm:ss" : "hh:mm:ss a", Locale.getDefault()).format(new Date(t));
    }

    public static String gmtOffset(long t) {
        int off = TimeZone.getDefault().getOffset(t) / 60000;
        char sign = off >= 0 ? '+' : '-';
        off = Math.abs(off);
        return String.format(Locale.US, "GMT %c%02d:%02d", sign, off / 60, off % 60);
    }

    public static String dateTime(long t, Prefs p, boolean withZone) {
        String s = date(t, p.dateFormat()) + "  " + time(t, p.use24h());
        if (withZone) s += "  " + gmtOffset(t);
        return s;
    }

    public static String distance(double meters, boolean imperial) {
        if (imperial) return String.format(Locale.US, "%.0f ft", meters * 3.28084);
        return String.format(Locale.US, "%.0f m", meters);
    }

    public static String accuracy(float meters, boolean imperial) {
        if (meters < 0) return "--";
        if (imperial) return String.format(Locale.US, "±%.0f ft", meters * 3.28084);
        return String.format(Locale.US, "±%.0f m", meters);
    }

    public static String temp(double c, boolean imperial) {
        if (Double.isNaN(c)) return "--";
        if (imperial) return String.format(Locale.US, "%.1f°F", c * 9 / 5 + 32);
        return String.format(Locale.US, "%.1f°C", c);
    }

    public static String speed(double kmh, boolean imperial) {
        if (Double.isNaN(kmh)) return "--";
        if (imperial) return String.format(Locale.US, "%.0f mph", kmh * 0.621371);
        return String.format(Locale.US, "%.0f km/h", kmh);
    }

    public static String cardinal(float deg) {
        String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int i = (int) Math.round(((deg % 360) + 360) % 360 / 45.0) % 8;
        return dirs[i];
    }

    public static String heading(float deg) {
        if (Float.isNaN(deg)) return "--";
        return String.format(Locale.US, "%s %.0f°", cardinal(deg), ((deg % 360) + 360) % 360);
    }

    public static String weatherText(int code) {
        if (code < 0) return "";
        if (code == 0) return "Clear sky";
        if (code <= 2) return "Partly cloudy";
        if (code == 3) return "Overcast";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Showers";
        if (code >= 85 && code <= 86) return "Snow showers";
        if (code >= 95) return "Thunderstorm";
        return "Weather";
    }

    public static String weatherEmoji(int code) {
        if (code < 0) return "🌡";          // thermometer
        if (code == 0) return "☀️";          // sun
        if (code <= 2) return "⛅";                // sun behind cloud
        if (code == 3) return "☁️";          // cloud
        if (code == 45 || code == 48) return "🌫️";
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return "❄️";
        if (code >= 95) return "⛈️";
        return "🌧️";                   // rain cloud
    }

    /** WGS84 lat/lon to UTM, e.g. "43P 774426E 1435493N". */
    public static String utm(double lat, double lon) {
        if (lat < -80 || lat > 84) return String.format(Locale.US, "%.5f, %.5f", lat, lon);
        int zone = (int) Math.floor((lon + 180) / 6) + 1;
        if (lat >= 56 && lat < 64 && lon >= 3 && lon < 12) zone = 32;
        if (lat >= 72) {
            if (lon >= 0 && lon < 9) zone = 31;
            else if (lon >= 9 && lon < 21) zone = 33;
            else if (lon >= 21 && lon < 33) zone = 35;
            else if (lon >= 33 && lon < 42) zone = 37;
        }
        String bands = "CDEFGHJKLMNPQRSTUVWX";
        char band = bands.charAt(Math.min(19, (int) Math.floor((lat + 80) / 8)));

        double a = 6378137.0, f = 1 / 298.257223563, k0 = 0.9996;
        double e2 = f * (2 - f), ep2 = e2 / (1 - e2);
        double phi = Math.toRadians(lat);
        double lam = Math.toRadians(lon);
        double lam0 = Math.toRadians((zone - 1) * 6 - 180 + 3);
        double n = a / Math.sqrt(1 - e2 * Math.sin(phi) * Math.sin(phi));
        double t = Math.tan(phi) * Math.tan(phi);
        double c = ep2 * Math.cos(phi) * Math.cos(phi);
        double aa = Math.cos(phi) * (lam - lam0);
        double e4 = e2 * e2, e6 = e4 * e2;
        double m = a * ((1 - e2 / 4 - 3 * e4 / 64 - 5 * e6 / 256) * phi
                - (3 * e2 / 8 + 3 * e4 / 32 + 45 * e6 / 1024) * Math.sin(2 * phi)
                + (15 * e4 / 256 + 45 * e6 / 1024) * Math.sin(4 * phi)
                - (35 * e6 / 3072) * Math.sin(6 * phi));
        double x = k0 * n * (aa + (1 - t + c) * Math.pow(aa, 3) / 6
                + (5 - 18 * t + t * t + 72 * c - 58 * ep2) * Math.pow(aa, 5) / 120) + 500000.0;
        double y = k0 * (m + n * Math.tan(phi) * (aa * aa / 2
                + (5 - t + 9 * c + 4 * c * c) * Math.pow(aa, 4) / 24
                + (61 - 58 * t + t * t + 600 * c - 330 * ep2) * Math.pow(aa, 6) / 720));
        if (lat < 0) y += 10000000.0;
        return String.format(Locale.US, "%d%c %.0fE %.0fN", zone, band, x, y);
    }
}
