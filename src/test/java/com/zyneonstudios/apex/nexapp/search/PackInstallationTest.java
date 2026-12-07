package com.zyneonstudios.apex.nexapp.search;

import com.zyneonstudios.apex.nexapp.launchprocess.MinecraftVersionUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.*;
import java.util.zip.*;

import static org.junit.jupiter.api.Assertions.*;

class PackInstallationTest {
    @TempDir Path temp;

    @Test void clientOverridesWinAndServerOverridesAreExcluded() throws Exception {
        Path archive = temp.resolve("pack.zip"), dir = Files.createDirectory(temp.resolve("instance"));
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (String layer : new String[]{"overrides","client-overrides","server-overrides"}) {
                zip.putNextEntry(new ZipEntry(layer+"/config/example.txt"));
                zip.write(layer.getBytes()); zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry("overrides/options.txt")); zip.write(1); zip.closeEntry();
        }
        var job = new PackJobs.Job("modrinth","project","version","Test",temp);
        try (var zip = new ZipFile(archive.toFile())) {
            PackInstaller.extract(job,zip,dir,"overrides/");
            PackInstaller.extract(job,zip,dir,"client-overrides/");
        }
        assertEquals("client-overrides",Files.readString(dir.resolve("config/example.txt")));
        assertTrue(Files.isRegularFile(dir.resolve("options.txt")));
    }

    @Test void requiresTheRequestedFileBeforeContinuing() throws Exception {
        var job = new PackJobs.Job("curseforge","project","version","Test",temp);
        Path valid = Files.writeString(temp.resolve("download.jar"),"test file");
        Path wrong = Files.writeString(temp.resolve("different.jar"),"different file");
        Path target = temp.resolve("mods/expected.jar");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(valid)));
        try (var worker = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> result = worker.submit(() -> {
                job.awaitFile(target,"expected.jar","https://www.curseforge.com/example","SHA-1",hash);
                return null;
            });
            try {
                long deadline = System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
                while (!job.status().state().equals("NEEDS_FILE") && System.nanoTime()<deadline) Thread.sleep(5);
                assertEquals("NEEDS_FILE",job.status().state());
                assertThrows(IOException.class,() -> job.supplyFile(wrong));
                assertFalse(Files.exists(target));
                job.supplyFile(valid);
                result.get(5,TimeUnit.SECONDS);
                assertEquals(Files.readString(valid),Files.readString(target));
                assertEquals("RUNNING",job.status().state());
            } finally { job.control("cancel"); }
        }
    }

    @Test void cancellingAPausedTransferReleasesTheWorker() throws Exception {
        var job = new PackJobs.Job("nex","id","version","Test",temp);
        job.control("pause");
        try (var worker = Executors.newVirtualThreadPerTaskExecutor()) {
            var result = worker.submit(() -> { job.check(); return true; });
            job.control("cancel");
            var failure = assertThrows(ExecutionException.class,() -> result.get(5,TimeUnit.SECONDS));
            assertInstanceOf(java.io.InterruptedIOException.class,failure.getCause());
        }
    }

    @Test void selectsJava21StartingWithMinecraft1205() {
        assertEquals(MinecraftVersionUtils.Type.OLD,MinecraftVersionUtils.getType("1.20.4"));
        assertEquals(MinecraftVersionUtils.Type.SEMI_NEW,MinecraftVersionUtils.getType("1.20.5"));
        assertEquals(MinecraftVersionUtils.Type.SEMI_NEW,MinecraftVersionUtils.getType("1.20.6"));
    }
}
