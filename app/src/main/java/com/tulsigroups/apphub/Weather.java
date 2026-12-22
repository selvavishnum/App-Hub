package com.tulsigroups.apphub;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The weather of one city, from Open-Meteo (free, no key, data by Open-Meteo.com, CC BY 4.0).
 * Only a city name (search) or its coordinates rounded to 2 places (about 1 km) leave the phone.
 * The answer is kept 30 minutes in cacheDir. Nothing runs in the background: it is read while the card is on the screen.
 */
public final class Weather {
    public static final class Place {
        public final String name;
        public final double lat, lon;
        public final String region;

        Place(String name, String region, double lat, double lon) {
            this.name = name.replace('|', ' ');
            this.region = region;
            this.lat = lat;
            this.lon = lon;
        }

        /** The text kept in the card: "name|lat|lon". */
        public String pack() {
            return name + "|" + String.format(Locale.US, "%.2f|%.2f", lat, lon);
        }

        public static Place parse(String saved) {
            if (saved == null) return null;
            String[] part = saved.split("\\|");
            if (part.length != 3) return null;
            try {
                return new Place(part[0], "", Double.parseDouble(part[1]), Double.parseDouble(part[2]));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        String key() {
            return String.format(Locale.US, "%.2f,%.2f", lat, lon);
        }
    }

    public static final class Now {
        public final double temp, high, low;
        public final int code;
        public final boolean day;
        public final long time;

        Now(double temp, double high, double low, int code, boolean day, long time) {
            this.temp = temp;
            this.high = high;
            this.low = low;
            this.code = code;
            this.day = day;
            this.time = time;
        }
    }

    private static final long FRESH = 30 * 60 * 1000L;

    private Weather() {
    }

    private static File file(Context context, Place place) {
        return new File(context.getCacheDir(), "weather_" + Integer.toHexString(place.key().hashCode()) + ".json");
    }

    public static boolean stale(Now now) {
        return System.currentTimeMillis() - now.time > FRESH;
    }

    /** What was fetched last, if anything. Cheap: a small file. */
    public static Now cached(Context context, Place place) {
        File file = file(context, place);
        if (!file.exists()) return null;
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[2048];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            JSONObject o = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            return new Now(o.getDouble("t"), o.getDouble("h"), o.getDouble("l"), o.getInt("c"), o.getBoolean("d"), o.getLong("x"));
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    /** Asks Open-Meteo. Call off the screen thread. Null if there is no connection or the answer is not understood. */
    public static Now refresh(Context context, Place place) {
        try {
            String url = String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                    + "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
                    place.lat, place.lon);
            JSONObject root = new JSONObject(Net.get(url));
            JSONObject current = root.getJSONObject("current");
            JSONObject daily = root.getJSONObject("daily");
            Now now = new Now(current.getDouble("temperature_2m"), daily.getJSONArray("temperature_2m_max").getDouble(0),
                    daily.getJSONArray("temperature_2m_min").getDouble(0), current.getInt("weather_code"),
                    current.optInt("is_day", 1) == 1, System.currentTimeMillis());
            JSONObject save = new JSONObject().put("t", now.temp).put("h", now.high).put("l", now.low).put("c", now.code).put("d", now.day).put("x", now.time);
            File side = new File(context.getCacheDir(), "weather.tmp");
            try (FileOutputStream out = new FileOutputStream(side)) {
                out.write(save.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (!side.renameTo(file(context, place))) side.delete();
            return now;
        } catch (IOException | JSONException | RuntimeException e) {
            return null;
        }
    }

    /** Cities that match a name. Only the typed name is sent. Call off the screen thread. Null when it cannot be asked. */
    public static List<Place> search(String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.length() < 2) return new ArrayList<>();
        try {
            String url = "https://geocoding-api.open-meteo.com/v1/search?count=6&language=en&format=json&name=" + URLEncoder.encode(clean, "UTF-8");
            JSONObject root = new JSONObject(Net.get(url));
            JSONArray list = root.optJSONArray("results");
            List<Place> found = new ArrayList<>();
            for (int i = 0; list != null && i < list.length(); i++) {
                JSONObject one = list.getJSONObject(i);
                String region = one.optString("admin1", "");
                String country = one.optString("country", "");
                found.add(new Place(one.getString("name"), region.isEmpty() ? country : region + ", " + country, one.getDouble("latitude"), one.getDouble("longitude")));
            }
            return found;
        } catch (IOException | JSONException | RuntimeException e) {
            return null;
        }
    }

    /** The kind of picture for a WMO weather code. */
    public static String kind(int code) {
        if (code == 0) return "sun";
        if (code <= 2) return "partly";
        if (code == 3) return "cloud";
        if (code == 45 || code == 48) return "fog";
        if (code >= 51 && code <= 67 || code >= 80 && code <= 82) return "rain";
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return "snow";
        if (code >= 95) return "storm";
        return "cloud";
    }

    public static String describe(int code) {
        switch (kind(code)) {
            case "sun": return "Clear";
            case "partly": return "Partly cloudy";
            case "fog": return "Fog";
            case "rain": return code >= 80 ? "Showers" : code >= 61 ? "Rain" : "Drizzle";
            case "snow": return "Snow";
            case "storm": return "Thunderstorm";
            default: return "Cloudy";
        }
    }
}
