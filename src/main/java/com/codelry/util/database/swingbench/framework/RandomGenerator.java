package com.codelry.util.database.swingbench.framework;

import java.util.concurrent.ThreadLocalRandom;

public final class RandomGenerator {
    private RandomGenerator() {
    }

    public static int randomInteger(int min, int maxInclusive) {
        if (maxInclusive < min) {
            return min;
        }
        return ThreadLocalRandom.current().nextInt(min, maxInclusive + 1);
    }

    public static long randomLong(long min, long maxInclusive) {
        if (maxInclusive < min) {
            return min;
        }
        if (maxInclusive == min) {
            return min;
        }
        long bound = maxInclusive - min + 1;
        return min + (long) (ThreadLocalRandom.current().nextDouble() * bound);
    }

    public static double randomDouble(double min, double maxInclusive) {
        return min + ThreadLocalRandom.current().nextDouble() * (maxInclusive - min);
    }

    public static <T> T pick(java.util.List<T> items) {
        if (items == null || items.isEmpty()) {
            return null;
        }
        return items.get(ThreadLocalRandom.current().nextInt(items.size()));
    }
}
