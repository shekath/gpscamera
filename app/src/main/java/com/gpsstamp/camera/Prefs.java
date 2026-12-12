package com.gpsstamp.camera;

import android.content.Context;
import android.content.SharedPreferences;

/** Typed wrapper around the app's SharedPreferences. */
public final class Prefs {
    public static final String TEMPLATE = "template";
    public static final String COORD_FORMAT = "coord_format";
    public static final String DATE_FORMAT = "date_format";
    public static final String USE_24H = "use_24h";
    public static final String UNITS = "units";
    public static final String MAP_TYPE = "map_type";
    public static final String MAP_ZOOM = "map_zoom";
    public static final String POSITION_TOP = "position_top";
    public static final String OPACITY = "opacity";
    public static final String TEXT_SCALE = "text_scale";
    public static final String ACCENT = "accent";
    public static final String TITLE = "title";
    public static final String NOTE = "note";
    public static final String SHOW_MAP = "show_map";
    public static final String SHOW_ADDRESS = "show_address";
    public static final String SHOW_LATLON = "show_latlon";
    public static final String SHOW_DATETIME = "show_datetime";
    public static final String SHOW_TIMEZONE = "show_timezone";
    public static final String SHOW_WEATHER = "show_weather";
    public static final String SHOW_COMPASS = "show_compass";
    public static final String SHOW_ALTITUDE = "show_altitude";
    public static final String SHOW_ACCURACY = "show_accuracy";
    public static final String SHOW_NOTE = "show_note";
    public static final String SHOW_WATERMARK = "show_watermark";
    public static final String SAVE_ORIGINAL = "save_original";
    public static final String JPEG_QUALITY = "jpeg_quality";
    public static final String FLASH = "flash";
    public static final String TIMER = "timer";
    public static final String GRID = "grid";
    public static final String FACING = "facing";
    public static final String MODE = "mode";
    public static final String VIDEO_QUALITY = "video_quality";
    public static final String RECORD_AUDIO = "record_audio";

    public static final int MODE_SHARE = 0, MODE_PHOTO = 1, MODE_VIDEO = 2;

    public static final int[] ACCENTS = {
            0xFFFFC107, 0xFF4CAF50, 0xFF2196F3, 0xFFF44336,
            0xFFFFFFFF, 0xFFAB47BC, 0xFFFF7043, 0xFF26C6DA
    };
    public static final String[] ACCENT_NAMES = {
            "Amber", "Green", "Blue", "Red", "White", "Purple", "Orange", "Cyan"
    };

    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() { return sp; }

    public int getInt(String k, int def) { return sp.getInt(k, def); }
    public boolean getBool(String k, boolean def) { return sp.getBoolean(k, def); }
    public String getString(String k, String def) { return sp.getString(k, def); }
    public void put(String k, int v) { sp.edit().putInt(k, v).apply(); }
    public void put(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
    public void put(String k, String v) { sp.edit().putString(k, v).apply(); }

    public int template() { return sp.getInt(TEMPLATE, 0); }
    public int coordFormat() { return sp.getInt(COORD_FORMAT, 0); }
    public int dateFormat() { return sp.getInt(DATE_FORMAT, 0); }
    public boolean use24h() { return sp.getBoolean(USE_24H, false); }
    public boolean imperial() { return sp.getInt(UNITS, 0) == 1; }
    public int mapType() { return sp.getInt(MAP_TYPE, 0); }
    public int mapZoom() { return sp.getInt(MAP_ZOOM, 16); }
    public boolean positionTop() { return sp.getBoolean(POSITION_TOP, false); }
    public int opacity() { return sp.getInt(OPACITY, 60); }
    public int textScale() { return sp.getInt(TEXT_SCALE, 100); }
    public int accent() {
        int i = sp.getInt(ACCENT, 0);
        return ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, i))];
    }
    public String title() { return sp.getString(TITLE, ""); }
    public String note() { return sp.getString(NOTE, ""); }
    public boolean showMap() { return sp.getBoolean(SHOW_MAP, true); }
    public boolean showAddress() { return sp.getBoolean(SHOW_ADDRESS, true); }
    public boolean showLatLon() { return sp.getBoolean(SHOW_LATLON, true); }
    public boolean showDateTime() { return sp.getBoolean(SHOW_DATETIME, true); }
    public boolean showTimezone() { return sp.getBoolean(SHOW_TIMEZONE, true); }
    public boolean showWeather() { return sp.getBoolean(SHOW_WEATHER, true); }
    public boolean showCompass() { return sp.getBoolean(SHOW_COMPASS, true); }
    public boolean showAltitude() { return sp.getBoolean(SHOW_ALTITUDE, true); }
    public boolean showAccuracy() { return sp.getBoolean(SHOW_ACCURACY, true); }
    public boolean showNote() { return sp.getBoolean(SHOW_NOTE, true); }
    public boolean showWatermark() { return sp.getBoolean(SHOW_WATERMARK, true); }
    public boolean saveOriginal() { return sp.getBoolean(SAVE_ORIGINAL, false); }
    public int mode() { return sp.getInt(MODE, MODE_PHOTO); }
    public boolean highVideo() { return sp.getInt(VIDEO_QUALITY, 0) == 1; }
    public boolean recordAudio() { return sp.getBoolean(RECORD_AUDIO, true); }
    public int jpegQuality() { return sp.getInt(JPEG_QUALITY, 92); }
}
