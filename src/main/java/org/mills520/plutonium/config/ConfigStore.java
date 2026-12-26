// SPDX-License-Identifier: LGPL-3.0-only
package org.mills520.plutonium.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.EnumSet;
import java.util.Optional;

/** Reads startup settings without rewriting an existing user configuration. */
public final class ConfigStore {
    private static final long MAX_BYTES = 65536;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private ConfigStore() {
    }

    public record LoadResult(PlutoniumConfig config, Optional<String> warning) {
    }

    public static LoadResult load(Path file) throws IOException {
        return load(file, false);
    }

    public static LoadResult loadClient(Path file) throws IOException {
        return load(file, true);
    }

    private static LoadResult load(Path file, boolean client) throws IOException {
        if (!Files.exists(file)) {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try {
                Files.writeString(file, defaultJson(client), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } catch (FileAlreadyExistsException ignored) {
                // Another process created it: read that file without replacing it.
            }
        }
        if (Files.size(file) > MAX_BYTES) {
            return fallback("Configuration exceeds 64 KiB; original file retained.");
        }
        String text = Files.readString(file, StandardCharsets.UTF_8);
        try {
            return new LoadResult(parse(text), Optional.empty());
        } catch (JsonParseException | IllegalArgumentException | IllegalStateException e) {
            return fallback("Invalid or unsupported configuration: " + e.getMessage()
                    + "; original file retained.");
        }
    }

    private static LoadResult fallback(String warning) {
        return new LoadResult(PlutoniumConfig.defaults(), Optional.of(warning));
    }

    private static PlutoniumConfig parse(String text) {
        JsonElement element;
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            reader.setStrictness(Strictness.STRICT);
            element = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("Only one JSON object is allowed");
            }
        } catch (IOException e) {
            throw new JsonParseException(e);
        }
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("Root must be an object");
        }
        JsonObject root = element.getAsJsonObject();
        if (root.has("schemaVersion")) {
            JsonElement schema = root.get("schemaVersion");
            if (!schema.isJsonPrimitive() || !schema.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("schemaVersion must be an integer");
            }
            int version;
            try {
                version = schema.getAsBigDecimal().intValueExact();
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("schemaVersion must be an integer", e);
            }
            if (version != PlutoniumConfig.SCHEMA_VERSION) {
                throw new IllegalArgumentException("Unsupported schemaVersion " + version);
            }
        }
        boolean logStartup = bool(root, "logStartup", true);
        boolean experimental = bool(root, "experimental", false);
        EnumSet<OptimizationArea> requested = EnumSet.noneOf(OptimizationArea.class);
        if (root.has("modules")) {
            JsonElement modules = root.get("modules");
            if (!modules.isJsonObject()) {
                throw new IllegalArgumentException("modules must be an object");
            }
            for (OptimizationArea area : OptimizationArea.values()) {
                if (bool(modules.getAsJsonObject(), area.key(), false)) {
                    requested.add(area);
                }
            }
        }
        return new PlutoniumConfig(logStartup, experimental, requested);
    }

    private static boolean bool(JsonObject object, String key, boolean fallback) {
        if (!object.has(key)) {
            return fallback;
        }
        JsonElement value = object.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException(key + " must be a boolean");
        }
        return value.getAsBoolean();
    }

    private static String defaultJson(boolean client) {
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", PlutoniumConfig.SCHEMA_VERSION);
        root.addProperty("logStartup", true);
        root.addProperty("experimental", false);
        JsonObject modules = new JsonObject();
        for (OptimizationArea area : OptimizationArea.values()) {
            modules.addProperty(area.key(), client && area == OptimizationArea.TERRAIN_DRAWS);
        }
        root.add("modules", modules);
        return GSON.toJson(root) + System.lineSeparator();
    }
}
