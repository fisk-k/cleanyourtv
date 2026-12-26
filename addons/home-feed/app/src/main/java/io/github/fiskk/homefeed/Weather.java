package io.github.fiskk.homefeed;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The weather of one city from Open-Meteo, which asks for no account. Nothing runs by itself: it is fetched when the
 * launcher asks and what is known has gone old, and kept for the times in between.
 */
final class Weather {
    static final long FRESH_MS = 25 * 60_000, KNOWN_MS = 3 * 60 * 60_000;
    /** WMO weather codes from here on are something falling from the sky. */
    static final int WET = 51;
    private static final int LIKELY = 50;
    /** Where people read a thermometer in Fahrenheit. */
    private static final List<String> FAHRENHEIT = Arrays.asList("US", "BS", "BZ", "KY", "PW", "FM", "MH", "LR");

    /** A city as the search finds it. */
    static final class Place {
        final String name, region, country, code;
        final double latitude, longitude;

        Place(String name, String region, String country, String code, double latitude, double longitude) {
            this.name = name;
            this.region = region;
            this.country = country;
            this.code = code;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        /** "Region, Country", without what repeats the name. */
        String where() {
            boolean told = region == null || region.isEmpty() || region.equals(name);
            return told ? country : country == null || country.isEmpty() ? region : region + ", " + country;
        }
    }

    private Weather() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("weather", Context.MODE_PRIVATE);
    }

    /** The city's name, or null before one is chosen. */
    static String place(Context context) {
        return prefs(context).getString("place", null);
    }

    static boolean fahrenheit(Context context) {
        SharedPreferences prefs = prefs(context);
        return prefs.getBoolean("fahrenheit", FAHRENHEIT.contains(prefs.getString("country", "")));
    }

    static void choose(Context context, Place place) {
        prefs(context).edit().putString("place", place.name).putString("country", place.code)
                .putString("latitude", rounded(place.latitude)).putString("longitude", rounded(place.longitude)).remove("at").apply();
    }

    static void forget(Context context) {
        prefs(context).edit().clear().apply();
    }

    static void useFahrenheit(Context context, boolean on) {
        prefs(context).edit().putBoolean("fahrenheit", on).remove("at").apply();
    }

    /** About a kilometre: the forecast is no finer than that, and nobody needs to know more. */
    static String rounded(double degrees) {
        return String.format(Locale.ROOT, "%.2f", degrees);
    }

    /**
     * Degrees, WMO code, 1 by day, the code of the next rain or snow (0 for none), when it starts, and when all this was
     * read; null when there is no city, or nothing recent to say about it.
     *
     * @param ask whether to go and get it when it is not fresh; that waits for the network
     */
    static long[] now(Context context, boolean ask, long now) {
        return now(prefs(context), ask, now, prefs -> fetch(context, prefs));
    }

    /** Goes for the weather and writes it down. */
    interface Fetch {
        void into(SharedPreferences prefs) throws IOException, JSONException;
    }

    static long[] now(SharedPreferences prefs, boolean ask, long now, Fetch fetch) {
        if (prefs.getString("place", null) == null) return null;
        long at = prefs.getLong("at", 0);
        if (ask && (now - at > FRESH_MS || at > now)) {
            try {
                fetch.into(prefs);
                at = now = prefs.getLong("at", 0);   // it took a while: what was just read is of now, not of later
            } catch (IOException | JSONException | RuntimeException offline) {
                android.util.Log.i("HomeFeed", "No weather: " + offline);
            }
        }
        if (at == 0 || now - at > KNOWN_MS || at > now) return null;
        long next = prefs.getLong("next_at", 0);
        return new long[] {prefs.getInt("degrees", 0), prefs.getInt("code", 0), prefs.getBoolean("day", true) ? 1 : 0,
                next > now ? prefs.getInt("next_code", 0) : 0, next > now ? next : 0, at};
    }

    private static void fetch(Context context, SharedPreferences prefs) throws IOException, JSONException {
        String address = "https://api.open-meteo.com/v1/forecast?latitude=" + prefs.getString("latitude", "0") + "&longitude="
                + prefs.getString("longitude", "0") + "&current=temperature_2m,weather_code,is_day"
                + "&hourly=weather_code,precipitation_probability&forecast_hours=12&timeformat=unixtime&timezone=auto"
                + (fahrenheit(context) ? "&temperature_unit=fahrenheit" : "");
        JSONObject answer = new JSONObject(new String(Net.get(address, 64 << 10), StandardCharsets.UTF_8));
        JSONObject current = answer.getJSONObject("current"), hourly = answer.getJSONObject("hourly");
        int code = current.getInt("weather_code");
        JSONArray times = hourly.getJSONArray("time"), codes = hourly.getJSONArray("weather_code"), chances = hourly.getJSONArray("precipitation_probability");
        long now = System.currentTimeMillis();
        long[] starts = new long[times.length()];
        int[] kinds = new int[starts.length], likely = new int[starts.length];
        for (int i = 0; i < starts.length; i++) {
            starts[i] = times.getLong(i) * 1000;
            kinds[i] = codes.isNull(i) ? 0 : codes.getInt(i);
            likely[i] = chances.isNull(i) ? 0 : chances.getInt(i);
        }
        int next = next(code, now, starts, kinds, likely);
        prefs.edit().putInt("degrees", (int) Math.round(current.getDouble("temperature_2m"))).putInt("code", code)
                .putBoolean("day", current.getInt("is_day") == 1).putInt("next_code", next < 0 ? 0 : kinds[next])
                .putLong("next_at", next < 0 ? 0 : starts[next]).putLong("at", now).apply();
    }

    /** The first hour ahead that is likely to be wet, or -1: none is worth saying when it is wet already. */
    static int next(int code, long now, long[] starts, int[] codes, int[] likely) {
        if (code >= WET) return -1;
        for (int i = 0; i < starts.length; i++) if (starts[i] > now && codes[i] >= WET && likely[i] >= LIKELY) return i;
        return -1;
    }

    /** Cities by the beginning of their name, in {@code language}. Waits for the network. */
    static List<Place> search(String name, String language) throws IOException, JSONException {
        String address = "https://geocoding-api.open-meteo.com/v1/search?count=6&format=json&language=" + language
                + "&name=" + URLEncoder.encode(name, "UTF-8");
        JSONArray found = new JSONObject(new String(Net.get(address, 64 << 10), StandardCharsets.UTF_8)).optJSONArray("results");
        List<Place> out = new ArrayList<>();
        for (int i = 0; found != null && i < found.length(); i++) {
            JSONObject one = found.getJSONObject(i);
            out.add(new Place(one.getString("name"), one.optString("admin1"), one.optString("country"), one.optString("country_code"),
                    one.getDouble("latitude"), one.getDouble("longitude")));
        }
        return out;
    }
}
