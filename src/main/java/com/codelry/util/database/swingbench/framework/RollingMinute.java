package com.codelry.util.database.swingbench.framework;

import java.util.Arrays;

/**
 * Transactions-in-the-last-minute from cumulative completed counts, sampled once per second.
 * Matches Swingbench charbench TPM (rolling 60s) versus TPS (the latest sample).
 */
public final class RollingMinute {
    private final long[] counts = new long[60];
    private final long[] epochs = new long[60];
    private long lastTotal;
    private long lastDelta;

    public RollingMinute() {
        Arrays.fill(epochs, -1L);
    }

    /**
     * @param epochSecond wall-clock second of this sample
     * @param cumulativeCompleted completed transactions so far
     * @return transactions recorded in the samples that still fall inside the last 60 seconds
     */
    public long sample(long epochSecond, long cumulativeCompleted) {
        long delta = Math.max(0, cumulativeCompleted - lastTotal);
        lastTotal = cumulativeCompleted;
        lastDelta = delta;
        int slot = (int) Math.floorMod(epochSecond, 60);
        if (epochs[slot] == epochSecond) {
            counts[slot] += delta;
        } else {
            counts[slot] = delta;
            epochs[slot] = epochSecond;
        }
        long sum = 0;
        for (int i = 0; i < counts.length; i++) {
            if (epochs[i] >= 0 && epochSecond - epochs[i] < 60) {
                sum += counts[i];
            }
        }
        return sum;
    }

    public long lastDelta() {
        return lastDelta;
    }
}
