package com.gpsstamp.camera;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/** Current weather from Open-Meteo (free, no API key). */
public final class Weather {
    private Weather() {}

    /** Fills weather fields of d. Blocking; returns false when offline. */
    public static boolean fetch(double lat, double lon, StampData d) {
        HttpURLConnection con = null;
        try {
            String u = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                            + "&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code,surface_pressure",
                    lat, lon);
            con = (HttpURLConnection) new URL(u).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(10000);
            if (con.getResponseCode() != 200) return false;
            BufferedReader br = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            JSONObject cur = new JSONObject(sb.toString()).getJSONObject("current");
            synchronized (d) {
                d.tempC = cur.optDouble("temperature_2m", Double.NaN);
                d.humidity = cur.optInt("relative_humidity_2m", -1);
                d.windKmh = cur.optDouble("wind_speed_10m", Double.NaN);
                d.weatherCode = cur.optInt("weather_code", -1);
                d.pressureHpa = cur.optDouble("surface_pressure", Double.NaN);
            }
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (con != null) con.disconnect();
        }
    }
}
