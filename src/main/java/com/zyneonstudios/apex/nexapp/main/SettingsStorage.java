package com.zyneonstudios.apex.nexapp.main;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zyneonstudios.nexus.utilities.storage.JsonStorage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Multiple desktop requests can edit different keys in the same settings file. */
final class SettingsStorage extends JsonStorage {
    private final Path file;

    SettingsStorage(Path file) {
        super(file.toFile());
        this.file = file.toAbsolutePath();
    }

    private JsonObject read() throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    @Override
    public synchronized Object get(String key) {
        try {
            JsonElement value = read();
            for (String part : key.split("\\.")) {
                if (!value.isJsonObject()) return null;
                value = value.getAsJsonObject().get(part);
                if (value == null) return null;
            }
            return getGson().fromJson(value, Object.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public synchronized boolean ensure(String key, Object defaultValue) {
        return super.ensure(key, defaultValue);
    }

    @Override
    public synchronized boolean set(String key, Object value) {
        return update(key, getGson().toJsonTree(value));
    }

    @Override
    public synchronized boolean delete(String key) {
        return update(key, null);
    }

    private boolean update(String key, JsonElement value) {
        try {
            JsonObject root = read();
            JsonObject parent = root;
            String[] parts = key.split("\\.");
            for (int i = 0; i < parts.length - 1; i++) {
                JsonElement child = parent.get(parts[i]);
                if (child == null || !child.isJsonObject()) {
                    if (value == null) return true;
                    child = new JsonObject();
                    parent.add(parts[i], child);
                }
                parent = child.getAsJsonObject();
            }
            String leaf = parts[parts.length - 1];
            if (value == null) {
                if (parent.remove(leaf) == null) return true;
            } else {
                if (value.equals(parent.get(leaf))) return true;
                parent.add(leaf, value);
            }
            write(root);
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void write(JsonObject root) throws IOException {
        Path next = Files.createTempFile(file.getParent(), "settings-", ".tmp");
        try {
            Files.writeString(next, getGson().toJson(root));
            try {
                Files.move(next, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(next);
        }
    }
}
