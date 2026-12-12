package com.gpsstamp.camera;

/** Everything a stamp template can show. Mutable, but copied before use off the main thread. */
public final class StampData {
    public boolean hasFix;
    public double lat, lon;
    public boolean hasAlt;
    public double alt;
    public float accuracy = -1f;
    public float heading = Float.NaN;   // degrees, 0 = north
    public long time = System.currentTimeMillis();
    public String place = "";           // "City, State, Country"
    public String address = "";         // full street address
    public double tempC = Double.NaN;
    public int humidity = -1;
    public double windKmh = Double.NaN;
    public int weatherCode = -1;
    public double pressureHpa = Double.NaN;

    public StampData copy() {
        StampData d = new StampData();
        d.hasFix = hasFix; d.lat = lat; d.lon = lon;
        d.hasAlt = hasAlt; d.alt = alt; d.accuracy = accuracy;
        d.heading = heading; d.time = time;
        d.place = place; d.address = address;
        d.tempC = tempC; d.humidity = humidity; d.windKmh = windKmh;
        d.weatherCode = weatherCode; d.pressureHpa = pressureHpa;
        return d;
    }

    public boolean hasWeather() { return !Double.isNaN(tempC); }

    /** Sample values used for template previews before a GPS fix exists. */
    public static StampData sample() {
        StampData d = new StampData();
        d.hasFix = true;
        d.lat = 12.971599; d.lon = 77.594566;
        d.hasAlt = true; d.alt = 920; d.accuracy = 4.8f; d.heading = 48f;
        d.place = "Bengaluru, Karnataka, India";
        d.address = "MG Road, Shanthala Nagar, Ashok Nagar, Bengaluru, Karnataka 560001, India";
        d.tempC = 24.5; d.humidity = 62; d.windKmh = 11.2; d.weatherCode = 2; d.pressureHpa = 1012;
        return d;
    }
}
