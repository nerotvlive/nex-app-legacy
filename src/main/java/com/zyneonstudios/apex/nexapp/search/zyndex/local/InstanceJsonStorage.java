package com.zyneonstudios.apex.nexapp.search.zyndex.local;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zyneonstudios.nexus.utilities.storage.JsonStorage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

/** Uses closed streams for legacy storage, whose JsonStorage leaves a reader open on each access. */
public final class InstanceJsonStorage extends JsonStorage {
    public InstanceJsonStorage(File file) {
        super(file);
    }

    private JsonObject read() {
        try {
            return JsonParser.parseString(Files.readString(getJsonFile().toPath())).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override public Object get(String path) {
        JsonElement element = read();
        for (String part : path.split("\\.")) {
            if (element == null || !element.isJsonObject()) return null;
            element = element.getAsJsonObject().get(part);
        }
        return element == null ? null : getGson().fromJson(element, Object.class);
    }

    @Override public boolean set(String path, Object value) {
        return update(path, getGson().toJsonTree(value));
    }

    @Override public boolean delete(String path) {
        return update(path, null);
    }

    private synchronized boolean update(String path, JsonElement value) {
        JsonObject root = read();
        JsonObject node = root;
        String[] parts = path.split("\\.");
        for (int i = 0; i < parts.length - 1; i++) {
            if (!node.has(parts[i]) || !node.get(parts[i]).isJsonObject()) {
                if (value == null) return false;
                node.add(parts[i], new JsonObject());
            }
            node = node.getAsJsonObject(parts[i]);
        }
        String key = parts[parts.length - 1];
        if (value == null) {
            if (node.remove(key) == null) return false;
        } else node.add(key, value);
        try {
            Files.writeString(getJsonFile().toPath(), getGson().toJson(root));
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
