package com.zyneonstudios.apex.nexapp.downloads;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class PackDownload extends Download {
    private volatile List<Download> files = List.of();
    private final AtomicInteger completed = new AtomicInteger();

    protected PackDownload(String name, URL url, Path path, Collection<Download> files) {
        super(name, url, path);
        if (files == null) setPreparing(true);
        else setFileDownloads(files);
    }

    public Collection<Download> getFileDownloads() { return files; }
    public void setFileDownloads(Collection<Download> files) { this.files = List.copyOf(files); }
    @Override public boolean canPause() { return false; }
    @Override public synchronized void cancel() {
        super.cancel();
        files.forEach(Download::cancel);
    }
    @Override public double getPercent() {
        return getState() == DownloadManager.DownloadState.FINISHED ? 100 : files.isEmpty() ? 0 : completed.get() * 100.0 / files.size();
    }
    @Override protected void transfer() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
            var results = files.stream().map(file -> pool.submit(() -> {
                if (!file.start()) throw new IOException("Could not install " + file.getName());
                completed.incrementAndGet();
                return true;
            })).toList();
            for (var result : results) result.get();
        }
    }
}
