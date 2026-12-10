package com.dielruim.ours;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.List;
import java.util.Locale;

/** Адрес → координаты. Вызывать НЕ на главном потоке. */
public final class Geo {
    private Geo() {}

    public static double[] find(Context c, String query) {
        try {
            if (Geocoder.isPresent()) {
                List<Address> r = new Geocoder(c, Locale.getDefault()).getFromLocationName(query, 1);
                if (r != null && !r.isEmpty()) {
                    return new double[]{r.get(0).getLatitude(), r.get(0).getLongitude()};
                }
            }
        } catch (Exception ignored) {
        }
        return nominatim(query);
    }

    /** Бесплатный поиск OpenStreetMap (не чаще 1 запроса в секунду, нужен User-Agent). */
    private static double[] nominatim(String q) {
        HttpURLConnection h = null;
        try {
            URL u = new URL("https://nominatim.openstreetmap.org/search?format=json&limit=1&q="
                    + URLEncoder.encode(q, "UTF-8"));
            h = (HttpURLConnection) u.openConnection();
            h.setRequestProperty("User-Agent", "OursApp/1.0 (personal use)");
            h.setConnectTimeout(8000);
            h.setReadTimeout(8000);
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(h.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }
            JSONArray a = new JSONArray(sb.toString());
            if (a.length() == 0) return null;
            JSONObject o = a.getJSONObject(0);
            return new double[]{Double.parseDouble(o.getString("lat")), Double.parseDouble(o.getString("lon"))};
        } catch (Exception e) {
            return null;
        } finally {
            if (h != null) h.disconnect();
        }
    }
}