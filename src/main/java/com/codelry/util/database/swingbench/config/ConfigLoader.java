package com.codelry.util.database.swingbench.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.IOException;
import java.nio.file.Path;

public final class ConfigLoader {
    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory()).findAndRegisterModules();

    private ConfigLoader() {
    }

    public static WorkloadConfig load(Path path) throws IOException {
        return YAML.readValue(path.toFile(), WorkloadConfig.class);
    }

    public static ObjectMapper yamlMapper() {
        return YAML;
    }
}
