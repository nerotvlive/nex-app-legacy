package com.zyneonstudios.apex.nexapp.downloads;

import com.zyneonstudios.apex.nexapp.events.DownloadEndEvent;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.time.*;
import java.util.UUID;
import static com.zyneonstudios.apex.nexapp.downloads.DownloadManager.DownloadState.*;

public class Download {
    private final UUID uuid;
    private final String name;
    private final URL url;
    private final Path path;
    protected volatile DownloadManager.DownloadState state = WAITING;
    private volatile long received;
    private volatile long length = -1;
    private volatile Instant started;
    private volatile Instant ended;
    private volatile boolean busy;
    private volatile String error;
    private DownloadEndEvent finishEvent;
    private DownloadEndEvent failEvent;

    public Download(UUID id, URL url, Path path) { this(id, id.toString(), url, path); }
    public Download(String name, URL url, Path path) { this(UUID.randomUUID(), name, url, path); }
    public Download(UUID uuid, String name, URL url, Path path) {
        this.uuid = uuid;
        this.name = name;
        this.url = url;
        this.path = path;
    }

    public synchronized void setFinishEvent(DownloadEndEvent event) { finishEvent = event; }
    public synchronized void setFailEvent(DownloadEndEvent event) { failEvent = event; }
    public synchronized void pause() {
        if (canPause() && state == RUNNING) state = PAUSED;
    }
    public boolean canPause() { return true; }
    public synchronized boolean resume() {
        if (state != PAUSED || busy) return false;
        state = WAITING;
        return true;
    }
    public boolean isPreparing() { return state == PREPARING; }
    public synchronized void setPreparing(boolean value) {
        if (state == WAITING || state == PREPARING) state = value ? PREPARING : WAITING;
    }
    public synchronized void cancel() {
        if (!isFinished()) {
            ended = Instant.now();
            state = CANCELLED;
            if (!busy && failEvent != null) failEvent.execute();
        }
    }

    public boolean start() {
        synchronized (this) {
            if (state != WAITING || busy) return false;
            busy = true;
            if (started == null) started = Instant.now();
            state = RUNNING;
        }
        try {
            transfer();
            synchronized (this) {
                if (state != RUNNING) return false;
                if (finishEvent != null) finishEvent.execute();
                ended = Instant.now();
                state = FINISHED;
            }
            return true;
        } catch (Exception ex) {
            synchronized (this) {
                if (state != RUNNING) return false;
                error = ex.getMessage() == null ? "Download failed" : ex.getMessage();
                ended = Instant.now();
                state = FAILED;
            }
            NEXApplication.getLogger().err(name + ": " + error);
            if (failEvent != null) failEvent.execute();
            return false;
        } finally {
            synchronized (this) {
                busy = false;
                if (state == CANCELLED && failEvent != null) failEvent.execute();
            }
        }
    }

    protected void transfer() throws Exception {
        for (int attempt = 1; state == RUNNING; attempt++) {
            try {
                transferFile();
                return;
            } catch (IOException ex) {
                if (attempt >= 5 || state != RUNNING) throw ex;
                Thread.sleep(1000L * attempt);
            }
        }
    }

    private void transferFile() throws IOException {
        // Only resume bytes written by this download. A previous installation can use the same filename.
        long offset = received > 0 && Files.exists(path) ? Files.size(path) : 0;
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        try {
            if (offset > 0) connection.setRequestProperty("Range", "bytes=" + offset + "-");
            int status = connection.getResponseCode();
            if (status != 200 && status != 206) throw new IOException("Download returned HTTP " + status);
            boolean append = status == 206 && offset > 0;
            received = append ? offset : 0;
            long bytes = connection.getContentLengthLong();
            length = bytes < 0 ? -1 : received + bytes;
            Files.createDirectories(path.toAbsolutePath().getParent());
            try (var input = connection.getInputStream(); var output = new FileOutputStream(path.toFile(), append)) {
                byte[] buffer = new byte[32768];
                int count;
                while (state == RUNNING && (count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                    received += count;
                }
            }
            if (state == RUNNING && length >= 0 && received != length) throw new EOFException("Incomplete download");
        } finally {
            connection.disconnect();
        }
    }

    public String getName() { return name; }
    public URL getUrl() { return url; }
    public String getId() { return uuid.toString(); }
    public UUID getUuid() { return uuid; }
    public Path getPath() { return path; }
    public DownloadManager.DownloadState getState() { return state; }
    public String getError() { return error; }
    public boolean isFinished() { return state == FINISHED || state == FAILED || state == CANCELLED; }
    public Instant getStartTime() { return started; }
    public Duration getElapsedTime() {
        return started == null ? Duration.ZERO : Duration.between(started, ended == null ? Instant.now() : ended);
    }
    public int getFileSize() { return (int) Math.min(Integer.MAX_VALUE, length); }
    public long getSizeBytes() { return length; }
    public long getLastBytesRead() { return received; }
    public String getPercentString() { return (int) getPercent() + "%"; }
    public double getPercent() { return state == FINISHED ? 100 : length <= 0 ? 0 : Math.min(100, received * 100.0 / length); }
    public double getSpeedMbps() {
        long ms = getElapsedTime().toMillis();
        return ms <= 0 ? 0 : received * 1000.0 / (ms * 1048576.0);
    }
    public Duration getEstimatedRemainingTime() { return getEstimatedRemainingTime(getSpeedMbps()); }
    public Duration getEstimatedRemainingTime(double speed) {
        return speed <= 0 || length < received ? Duration.ZERO : Duration.ofSeconds((long)((length - received) / (speed * 1048576)));
    }
}
