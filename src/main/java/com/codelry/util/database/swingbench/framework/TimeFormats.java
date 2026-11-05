package com.codelry.util.database.swingbench.framework;

import java.time.Duration;

public final class TimeFormats {
    private TimeFormats() {
    }

    /**
     * Parses Swingbench-style times: {@code H:M:S}, {@code M:S}, or {@code S}.
     * Returns duration in milliseconds. {@code 0:0} / empty => 0.
     */
    public static long parseToMillis(String value) {
        if (value == null || value.isBlank() || "0:0".equals(value) || "0".equals(value)) {
            return 0;
        }
        String[] parts = value.trim().split(":");
        try {
            if (parts.length == 1) {
                return Long.parseLong(parts[0]) * 1000L;
            }
            if (parts.length == 2) {
                return (Long.parseLong(parts[0]) * 60 + Long.parseLong(parts[1])) * 1000L;
            }
            long h = Long.parseLong(parts[0]);
            long m = Long.parseLong(parts[1]);
            long s = Long.parseLong(parts[2]);
            return ((h * 3600) + (m * 60) + s) * 1000L;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static String formatDuration(long millis) {
        Duration d = Duration.ofMillis(Math.max(0, millis));
        long hours = d.toHours();
        long minutes = d.toMinutesPart();
        long seconds = d.toSecondsPart();
        return hours + ":" + pad(minutes) + ":" + pad(seconds);
    }

    /** Swingbench wizard style: {@code H:MM:SS.mmm}. */
    public static String formatDurationMillis(long millis) {
        long ms = Math.max(0, millis);
        long hours = ms / 3_600_000L;
        long minutes = (ms / 60_000L) % 60;
        long seconds = (ms / 1_000L) % 60;
        long fraction = ms % 1_000L;
        return hours + ":" + pad(minutes) + ":" + pad(seconds) + "." + pad3(fraction);
    }

    public static String formatCount(long value) {
        return String.format(java.util.Locale.US, "%,d", value);
    }

    private static String pad(long v) {
        return v < 10 ? "0" + v : Long.toString(v);
    }

    private static String pad3(long v) {
        if (v < 10) {
            return "00" + v;
        }
        if (v < 100) {
            return "0" + v;
        }
        return Long.toString(v);
    }
}
