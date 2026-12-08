package com.zyneonstudios.apex.nexapp.main;

import com.zyneonstudios.apex.nexapp.Main;
import com.zyneonstudios.apex.nexapp.downloads.Download;
import com.zyneonstudios.apex.nexapp.downloads.DownloadManager;
import java.util.*;
import java.util.concurrent.*;

public class NexusRunner {
    private final UUID runnerID = UUID.randomUUID();
    private ScheduledExecutorService executor;
    private volatile UUID downloading;
    private final Map<UUID, Double> samples = new LinkedHashMap<>();
    private int ticks = 58;

    public UUID getRunnerID() { return runnerID; }
    public boolean isStarted() { return executor != null; }
    public ScheduledExecutorService getExecutor() { return executor; }
    public UUID getDownloadingId() { return downloading; }

    public synchronized void start() {
        if (executor != null) return;
        executor = Executors.newSingleThreadScheduledExecutor();
        executor.scheduleWithFixedDelay(() -> {
            try {
                run();
            } catch (RuntimeException ex) {
                NEXApplication.getLogger().err("Runner: " + ex.getMessage());
            }
        }, 0, 1, TimeUnit.SECONDS);
    }

    protected void run() {
        NEXApplication app = NEXApplication.getInstance();
        if (++ticks >= 60) {
            ticks = 0;
            if (app.getApplicationFrame() != null && app.getApplicationFrame().isVisible() && !Main.getLogger().isDebugging()) {
                CompletableFuture.runAsync(Main::checkVersion);
            }
        }
        var downloads = app.getDownloadManager().getDownloads();
        UUID current = downloading;
        if (current != null) {
            Download active = downloads.get(current);
            if (active != null) addSample(current, active.getSpeedMbps());
            return;
        }
        for (Download next : downloads.values()) {
            if (next.getState() == DownloadManager.DownloadState.WAITING && !next.isPreparing()) {
                downloading = next.getUuid();
                Thread.startVirtualThread(() -> {
                    try { next.start(); } finally { downloading = null; }
                });
                break;
            }
        }
    }

    public synchronized void addSample(UUID id, double speed) {
        samples.put(id, speed);
        if (samples.size() > 20) samples.remove(samples.keySet().iterator().next());
    }
    public synchronized double getGlobalAverage() {
        return samples.values().stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }
}
