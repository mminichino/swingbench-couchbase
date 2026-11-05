package com.codelry.util.database.swingbench.keys;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CountersTest {
    @Test
    void shardIdsStayAboveTheLoadedRangeAndDoNotCollide() {
        long base = 1_000_001L;
        Set<Long> ids = new HashSet<>();
        for (long raw = 1; raw <= 20; raw++) {
            for (int shard = 0; shard < Counters.SHARDS; shard++) {
                long id = Counters.idFromShard(base, raw, shard);
                assertTrue(id >= base);
                assertTrue(ids.add(id), "duplicate id " + id);
            }
        }
        assertEquals(base, Counters.idFromShard(base, 1, 0));
        assertEquals(base + Counters.SHARDS, Counters.idFromShard(base, 2, 0));
        assertEquals(base + 1, Counters.idFromShard(base, 1, 1));
    }
}
