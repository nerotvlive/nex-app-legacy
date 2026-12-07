package com.zyneonstudios.apex.nexapp.main;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class SettingsStorageTest {
    @Test
    void simultaneousDesktopChangesPreserveOtherKeysAndLeaveAReadableFile(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("settings.json");
        Files.writeString(file, "{\"extension\":{\"name\":\"bestehend\"}}");
        var storage = new SettingsStorage(file);
        var start = new CountDownLatch(1);
        var writes = new ArrayList<Future<?>>();
        String[] keys = {"settings.minecraft.memory", "settings.discover.search.nex.revision", "settings.window.revision"};
        try (var workers = Executors.newFixedThreadPool(keys.length)) {
            for (String key : keys) {
                writes.add(workers.submit(() -> {
                    start.await();
                    for (int i = 0; i < 30; i++) {
                        assertTrue(storage.set(key, i));
                        assertEquals("bestehend", storage.getString("extension.name"));
                    }
                    return null;
                }));
            }
            start.countDown();
            for (var write : writes) write.get(10, TimeUnit.SECONDS);
        }
        var reopened = new SettingsStorage(file);
        for (String key : keys) assertEquals(29, reopened.getInt(key));
        assertTrue(reopened.ensure(keys[0], 1024));
        assertTrue(reopened.delete(keys[1]));
        assertFalse(reopened.has(keys[1]));
        assertEquals(29, reopened.getInt(keys[0]));
        assertEquals("bestehend", JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                .getAsJsonObject("extension").get("name").getAsString());
    }
}
