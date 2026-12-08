package com.zyneonstudios.apex.nexapp.search;

import com.zyneonstudios.apex.nexapp.downloads.Download;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import org.apache.commons.io.FileUtils;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.zyneonstudios.apex.nexapp.downloads.DownloadManager.DownloadState.*;

/** A pack appears in the library only after its files and metadata have been written. */
public class PackInstallation extends Download {
    public interface Installer {
        String prepare(PackInstallation job, Path unpacked, Path instance) throws Exception;
    }
    @FunctionalInterface
    public interface InstallFile<T, R> {
        R install(T file) throws Exception;
    }
    private final Installer installer;
    private final Set<Download> activeFiles = ConcurrentHashMap.newKeySet();
    private volatile int totalFiles;
    private final AtomicInteger completedFiles = new AtomicInteger();
    private boolean published;

    public PackInstallation(String name, URI project, File library, Installer installer) throws IOException {
        super(name, project.toURL(), library.toPath().toAbsolutePath());
        this.installer = installer;
    }

    public void enqueue() { NEXApplication.getInstance().getDownloadManager().addDownload(this); }
    public void setTotalFiles(int count) { totalFiles = count; }
    @Override public boolean canPause() { return false; }
    @Override public double getPercent() {
        if (getState() == FINISHED) return 100;
        double fractions = activeFiles.stream().mapToDouble(d -> d.getPercent() / 100).sum();
        return totalFiles <= 0 ? 0 : Math.min(99, 100 * (completedFiles.get() + fractions) / totalFiles);
    }
    @Override public synchronized void cancel() {
        if (published) return;
        super.cancel();
        activeFiles.forEach(Download::cancel);
    }

    public <T, R> List<R> installFiles(List<T> entries, InstallFile<T, R> installer) throws Exception {
        try (var pool = Executors.newFixedThreadPool(4)) {
            var tasks = entries.stream().map(entry -> pool.submit(() -> {
                requireRunning();
                return installer.install(entry);
            })).toList();
            try {
                List<R> result = new ArrayList<>(tasks.size());
                for (var task : tasks) result.add(task.get());
                return result;
            } catch (Exception ex) {
                tasks.forEach(task -> task.cancel(true));
                activeFiles.forEach(Download::cancel);
                if (ex instanceof ExecutionException && ex.getCause() instanceof Exception cause) throw cause;
                throw ex;
            }
        }
    }

    public void fetch(String url, Path dest) throws Exception {
        Download file = new Download(dest.getFileName().toString(), PackFiles.downloadUri(url).toURL(), dest);
        synchronized (this) {
            requireRunning();
            activeFiles.add(file);
        }
        try {
            if (!file.start()) throw new IOException("Could not download " + file.getName() + ": " + file.getError());
            completedFiles.incrementAndGet();
        } finally { activeFiles.remove(file); }
    }

    public static void verify(Path file, String algorithm, String expected) throws Exception {
        MessageDigest digest = MessageDigest.getInstance(algorithm);
        try (var in = new DigestInputStream(Files.newInputStream(file), digest)) { in.transferTo(OutputStream.nullOutputStream()); }
        if (!HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(expected)) throw new IOException("Checksum mismatch for " + file.getFileName());
    }

    private void requireRunning() throws IOException {
        if (state != RUNNING) throw new IOException("Installation cancelled");
    }

    @Override protected void transfer() throws Exception {
        Path workRoot = getPath().resolve(".nex-install");
        Files.createDirectories(workRoot);
        Path work = Files.createTempDirectory(workRoot, "pack-");
        try {
            Path instance = Files.createDirectory(work.resolve("instance"));
            String slug = installer.prepare(this, Files.createDirectory(work.resolve("package")), instance);
            synchronized (this) {
                requireRunning();
                if (!Files.isRegularFile(instance.resolve("zyneonInstance.json"))) throw new IOException("Missing instance metadata");
                synchronized (PackInstallation.class) {
                    LocalInstance.moveFile(instance, PackFiles.destination(getPath(), slug));
                }
                published = true;
            }
            NEXApplication.getInstance().getInstanceManager().reload();
        } finally {
            FileUtils.deleteQuietly(work.toFile());
        }
    }
}
