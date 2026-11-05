package com.codelry.util.database.swingbench.framework;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeFormatsTest {
    @Test
    void parsesSwingbenchTimes() {
        assertEquals(0, TimeFormats.parseToMillis("0:0"));
        assertEquals(10_000, TimeFormats.parseToMillis("10"));
        assertEquals(90_000, TimeFormats.parseToMillis("1:30"));
        assertEquals(3723000, TimeFormats.parseToMillis("1:2:3"));
    }

    @Test
    void formatsDuration() {
        assertEquals("0:01:30", TimeFormats.formatDuration(90_000));
        assertEquals("1:02:03", TimeFormats.formatDuration(3723000));
    }

    @Test
    void formatsWizardDurationAndCounts() {
        assertEquals("0:00:00.002", TimeFormats.formatDurationMillis(2));
        assertEquals("0:01:35.064", TimeFormats.formatDurationMillis(95_064));
        assertEquals("166,885", TimeFormats.formatCount(166_885));
    }
}
