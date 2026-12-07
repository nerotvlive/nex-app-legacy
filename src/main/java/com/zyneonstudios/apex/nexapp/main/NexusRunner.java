package com.zyneonstudios.apex.nexapp.main;

import com.zyneonstudios.apex.nexapp.Main;
import com.zyneonstudios.apex.nexapp.downloads.Download;
import com.zyneonstudios.apex.nexapp.downloads.DownloadManager;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The {@code NexusRunner} class is responsible for running tasks at a fixed rate.
 * It uses a {@link ScheduledExecutorService} to schedule the execution of the {@link #run()} method.
 */
public class NexusRunner {

    /**
     * The unique identifier for this runner instance.
     */
    private final UUID runnerID = UUID.randomUUID();

    private volatile UUID downloading = null;
    private CompletableFuture<Boolean> transfer;
    private double maxSpeedMbps = 0;
    private final int MAX_SAMPLES = 20;

    /**
     * Indicates whether the runner has been started.
     */
    private boolean started = false;

    /**
     * The executor service used to schedule tasks.
     */
    private ScheduledExecutorService executor;

    /**
     * Gets the unique identifier of this runner.
     *
     * @return The UUID of the runner.
     */
    public UUID getRunnerID() {
        return runnerID;
    }

    /**
     * Checks if the runner has been started.
     *
     * @return {@code true} if the runner has been started, {@code false} otherwise.
     */
    public boolean isStarted() {
        return started;
    }

    /**
     * Gets the executor service used by this runner.
     *
     * @return The {@link ScheduledExecutorService} instance.
     */
    public ScheduledExecutorService getExecutor() {
        return executor;
    }

    /**
     * Starts the runner, scheduling the {@link #run()} method to be executed at a fixed rate.
     * If the runner is already started, this method does nothing.
     */
    public void start() {
        if (!started) {
            started = true;
            executor = Executors.newScheduledThreadPool(1);
            executor.scheduleAtFixedRate(this::run, 0, 1, TimeUnit.SECONDS);
            NEXApplication.getLogger().log("Started runner with ID: " + runnerID);
        }
    }

    /**
     * The method that is executed periodically by the runner.
     * Currently, it does nothing but can be extended to perform specific tasks.
     */
    int c = 0; int u = 58;
    protected void run() {
        if (!started) {
            started = true;
            return;
        }

        checkVersion();
        if(c == 300) {
            c = 0;
            System.gc();
        }

        var app = NEXApplication.getInstance();
        if (app.getDownloadManager() == null || app.getApplicationFrame() == null) return;
        var downloads = app.getDownloadManager().getDownloads();
        if (transfer == null || transfer.isDone()) {
            downloading = null;
            transfer = null;
            for (Download download : downloads.values()) {
                if (download.getState() == DownloadManager.DownloadState.WAITING && !download.isPreparing()) {
                    downloading = download.getUuid();
                    transfer = CompletableFuture.supplyAsync(download::start);
                    break;
                }
            }
        } else {
            var active = downloads.get(downloading);
            if (active != null && active.getStartTime() != null) addSample(downloading,active.getSpeedMbps());
        }
        boolean active = downloading != null || com.zyneonstudios.apex.nexapp.search.PackJobs.hasActive();
        app.getApplicationFrame().executeJavaScript("document.getElementById('downloads-button')?.classList.toggle('has-downloads'," + active + ");"
                + "document.getElementById('downloads-icon')?.classList.toggle('downloading'," + active + ");");

        if (NEXApplication.getInstance().getApplicationFrame().getURL().contains("page=downloads")) {
            NEXApplication.getInstance().getDownloadManager().getDownloads().forEach((uuid, download) -> {
                if (download.getState().equals(DownloadManager.DownloadState.WAITING)||download.getState().equals(DownloadManager.DownloadState.PREPARING)||download.getState().equals(DownloadManager.DownloadState.PAUSED)) {
                    String id = download.getUuid()+"";
                    String name = download.getName();
                    String url = download.getUrl().toString();
                    String path = download.getPath().toString().replace("\\","/");
                    NEXApplication.getInstance().getApplicationFrame().executeJavaScript("addWaitingDownload(\""+id+"\",\""+name+"\",\""+url+"\",\""+path+"\",'Discover')");
                } else if (download.getState().equals(DownloadManager.DownloadState.RUNNING)) {
                    String id = download.getUuid()+"";
                    String name = download.getName();
                    String timeElapsed = download.getElapsedTime().getSeconds() + " seconds";
                    String timeRemaining = download.getEstimatedRemainingTime().getSeconds() + " seconds";
                    String sizeDownload = download.getFileSize()/1024/1024+" MB";
                    String sizeFile = download.getLastBytesRead()/1024/1024+" MB";
                    String progress = ((int)download.getPercent())+"";
                    String speedMbps = download.getSpeedMbps()+" MB/s";
                    String url = download.getUrl().toString();
                    String path = download.getPath().toString().replace("\\","/");
                    NEXApplication.getInstance().getApplicationFrame().executeJavaScript(
                            "updateRunningDownload(\""+id+"\",\""+name+"\",\""+timeElapsed+"\",\""+timeRemaining+"\",\""+sizeDownload+"\",\""+sizeFile+"\",\""+progress+"\",\""+speedMbps+"\",\""+url+"\",\""+path+"\",\""+download.getState()+"\")"
                    );
                } else if (download.getState().equals(DownloadManager.DownloadState.FINISHED) || download.getState().equals(DownloadManager.DownloadState.FAILED) || download.getState().equals(DownloadManager.DownloadState.CANCELLED)) {
                    String id = download.getUuid()+"";
                    String name = download.getName();
                    boolean success = download.getState().equals(DownloadManager.DownloadState.FINISHED);
                    NEXApplication.getInstance().getApplicationFrame().executeJavaScript("addHistoryDownload(\""+id+"-history\",\""+name+"\","+success+")");
                }
                NEXApplication.getInstance().getApplicationFrame().executeJavaScript("document.getElementById('max-speed').innerText = '"+maxSpeedMbps+" MB/s';");
                NEXApplication.getInstance().getApplicationFrame().executeJavaScript("document.getElementById('avg-speed').innerText = '"+getGlobalAverage()+" MB/s';");
            });
        }
    }

    private void checkVersion() {
        u++;
        if (u > 59) {
            u = 0;
            if(NEXApplication.getInstance().getApplicationFrame().isVisible()&&!Main.getLogger().isDebugging()) {
                Main.checkVersion();
            }
        }
    }

    private final Map<UUID, Double> lastMeasurements =
            Collections.synchronizedMap(new LinkedHashMap<UUID, Double>(MAX_SAMPLES, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, Double> eldest) {
                    return size() > MAX_SAMPLES;
                }
            });

    public void addSample(UUID downloadId, double speed) {
        lastMeasurements.put(downloadId, speed);
        if(speed>maxSpeedMbps) {
            maxSpeedMbps = speed;
        }
    }

    public double getGlobalAverage() {
        synchronized (lastMeasurements) {
            if (lastMeasurements.isEmpty()) return 0.0;

            double avg = lastMeasurements.values().stream()
                    .mapToDouble(Double::doubleValue)
                    .average()
                    .orElse(0.0);
            return Math.round(avg * 100.0) / 100.0;
        }
    }

    public UUID getDownloadingId() {
        return downloading;
    }
}