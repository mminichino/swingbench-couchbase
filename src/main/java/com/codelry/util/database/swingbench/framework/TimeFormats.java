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

    private static String pad(long v) {
        return v < 10 ? "0" + v : Long.toString(v);
    }
}
