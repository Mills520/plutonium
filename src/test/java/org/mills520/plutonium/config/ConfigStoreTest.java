// SPDX-License-Identifier: LGPL-3.0-only
package org.mills520.plutonium.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ConfigStoreTest {
    @TempDir
    Path directory;

    @Test
    void firstLaunchCreatesConservativeDefaultsAndCanReload() throws IOException {
        Path file = directory.resolve("nested/plutonium.json");
        var result = ConfigStore.load(file);
        assertTrue(Files.isRegularFile(file));
        assertTrue(result.warning().isEmpty());
        assertFalse(result.config().experimental());
        assertTrue(result.config().requestedAreas().isEmpty());
        assertEquals(result.config(), ConfigStore.load(file).config());
    }

    @Test
    void clientDefaultsOnlyEnableDrawReuse() throws IOException {
        Path file = directory.resolve("client/plutonium.json");
        var result = ConfigStore.loadClient(file);
        assertEquals(Set.of(OptimizationArea.TERRAIN_DRAWS), result.config().requestedAreas());
        assertFalse(result.config().experimental());
        assertEquals(result, ConfigStore.load(file));
    }

    @Test
    void clientPreservesExistingOptOutAndMalformedFiles() throws IOException {
        for (String original : new String[]{"{}", "{\"modules\":{\"terrainDraws\":false}}", "invalid"}) {
            Path file = write(original);
            assertTrue(ConfigStore.loadClient(file).config().requestedAreas().isEmpty());
            assertEquals(original, Files.readString(file));
        }
    }

    @Test
    void readsPreferencesWithoutEnablingUnrequestedAreas() throws IOException {
        Path file = write("""
                {"schemaVersion":1,"logStartup":false,"experimental":true,
                 "modules":{"rendering":true,"memory":true,"lighting":false}}
                """);
        var result = ConfigStore.load(file);
        assertTrue(result.warning().isEmpty());
        assertFalse(result.config().logStartup());
        assertTrue(result.config().experimental());
        assertEquals(Set.of(OptimizationArea.RENDERING, OptimizationArea.MEMORY),
                result.config().requestedAreas());
    }

    @Test
    void preservesUnknownFieldsAndFormattingInExistingFile() throws IOException {
        String original = "{\n  \"futureSetting\": 42, \"modules\": {\"futureArea\": true}\n}\n";
        Path file = write(original);
        assertTrue(ConfigStore.load(file).warning().isEmpty());
        assertEquals(original, Files.readString(file));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{", "null", "[]", "{} {}", "{\"schemaVersion\":2}",
            "{\"schemaVersion\":1.5}", "{\"schemaVersion\":\"1\"}",
            "{\"logStartup\":\"false\"}", "{\"experimental\":null}",
            "{\"modules\":null}", "{\"modules\":{\"rendering\":1}}",
            "{\"experimental\":true,}"
    })
    void invalidOrFutureSettingsFallBackWithoutDestroyingFile(String original) throws IOException {
        Path file = write(original);
        var result = ConfigStore.load(file);
        assertTrue(result.warning().isPresent());
        assertEquals(PlutoniumConfig.defaults(), result.config());
        assertEquals(original, Files.readString(file));
    }

    @Test
    void oversizedConfigurationIsPreservedAndRejected() throws IOException {
        String original = " ".repeat(65537);
        Path file = write(original);
        assertTrue(ConfigStore.load(file).warning().isPresent());
        assertEquals(original, Files.readString(file));
    }

    @Test
    void filesystemFailureDoesNotReplaceADirectoryWithAFile() {
        assertThrows(IOException.class, () -> ConfigStore.load(directory));
        assertTrue(Files.isDirectory(directory));
    }

    @Test
    void preferencesCannotBeChangedThroughTheInputSet() {
        var areas = EnumSet.of(OptimizationArea.MEMORY);
        var config = new PlutoniumConfig(true, false, areas);
        areas.clear();
        assertEquals(Set.of(OptimizationArea.MEMORY), config.requestedAreas());
        assertThrows(UnsupportedOperationException.class,
                () -> config.requestedAreas().clear());
    }

    private Path write(String contents) throws IOException {
        Path file = directory.resolve("plutonium.json");
        return Files.writeString(file, contents);
    }
}
