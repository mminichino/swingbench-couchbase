package com.codelry.util.database.swingbench.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigLoaderTest {
    @Test
    void loadsSoeClientYaml() throws Exception {
        WorkloadConfig cfg = ConfigLoader.load(Path.of("configs/soe-client.yaml"));
        assertEquals("Order Entry (SQL++)", cfg.name);
        assertEquals("soe", cfg.connection.scope);
        assertEquals("magma", cfg.connection.storageBackend);
        assertTrue(cfg.load.transactions.stream().anyMatch(t -> "NCR".equals(t.shortName)));
    }
}
