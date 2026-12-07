package com.zyneonstudios.apex.nexapp.search.zyndex.local;

import java.io.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import org.apache.commons.io.FileUtils;

public final class InstanceFiles {
    private InstanceFiles() {}

    // Nexus' JsonStorage and ReadableZynstance leave readers to the JDK cleaner.
    // On Windows a reader can briefly prevent moving or deleting an instance.
    private static void retryLocked(IOOperation operation) throws IOException {
        try {
            operation.run();
        } catch (IOException first) {
            if (File.separatorChar != '\\') throw first;
            System.gc();
            try { TimeUnit.MILLISECONDS.sleep(100); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw first; }
            operation.run();
        }
    }

    @FunctionalInterface
    private interface IOOperation { void run() throws IOException; }

    public static void move(Path source, Path target) throws IOException {
        retryLocked(() -> Files.move(source,target));
    }

    public static void delete(Path dir) throws IOException {
        retryLocked(() -> FileUtils.deleteDirectory(dir.toFile()));
    }
}
