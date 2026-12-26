package com.gathin.tvhome;

/** The weather as the Home feed add-on tells it, in the WMO's codes, and how Home says and draws each of them. */
final class Weather {
    final int degrees, code;
    final boolean day;
    /** What falls from the sky next, 0 for nothing soon, and when it starts. */
    final int nextCode;
    final long nextAt;

    Weather(int degrees, int code, boolean day, int nextCode, long nextAt) {
        this.degrees = degrees;
        this.code = code;
        this.day = day;
        this.nextCode = nextCode;
        this.nextAt = nextAt;
    }

    static int icon(int code, boolean day) {
        if (code <= 1) return day ? R.drawable.ic_sky_clear : R.drawable.ic_sky_night;
        if (code == 2) return day ? R.drawable.ic_sky_partly : R.drawable.ic_sky_partly_night;
        if (code == 45 || code == 48) return R.drawable.ic_sky_fog;
        if (code < 51) return R.drawable.ic_sky_cloudy;
        if (code >= 95) return R.drawable.ic_sky_storm;
        return snow(code) ? R.drawable.ic_sky_snow : R.drawable.ic_sky_rain;
    }

    static int words(int code) {
        if (code == 0) return R.string.sky_clear;
        if (code == 1) return R.string.sky_mostly_clear;
        if (code == 2) return R.string.sky_partly;
        if (code == 45 || code == 48) return R.string.sky_fog;
        if (code < 51) return R.string.sky_cloudy;
        if (code >= 95) return R.string.sky_storm;
        if (snow(code)) return R.string.sky_snow;
        if (code < 60) return R.string.sky_drizzle;
        return code < 80 ? R.string.sky_rain : R.string.sky_showers;
    }

    /** "Rain around 7 PM", for {@link #nextCode}. */
    static int soon(int code) {
        return code >= 95 ? R.string.sky_storm_soon : snow(code) ? R.string.sky_snow_soon : R.string.sky_rain_soon;
    }

    private static boolean snow(int code) {
        return code >= 71 && code <= 77 || code == 85 || code == 86;
    }
}
