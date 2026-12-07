package com.zyneonstudios.apex.nexapp.search;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

public final class PackJobs {
    public record Status(String id, String name, String state, String detail, int done, int total, long bytes,
                         long started, long ended, String path, String filePage) {}
    private static final Map<String, Job> jobs = new LinkedHashMap<>();
    private static final Executor workers = Executors.newVirtualThreadPerTaskExecutor();

    static final class Job {
        final String id = UUID.randomUUID().toString();
        final String source, project, version, name;
        final Path root;
        final long started = Instant.now().getEpochSecond();
        String state = "WAITING", detail = "", path = "", filePage = "";
        long ended;
        private RequiredFile required;
        volatile int done, total;
        volatile long bytes;

        Job(String source, String project, String version, String name, Path root) {
            this.source = source; this.project = project; this.version = version; this.name = name; this.root = root;
        }
        synchronized Status status() { return new Status(id, name, state, detail, done, total, bytes, started, ended, path, filePage); }
        synchronized void check() throws InterruptedIOException {
            while (state.equals("PAUSED")) {
                try { wait(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new InterruptedIOException(); }
            }
            if (state.equals("CANCELLED")) throw new InterruptedIOException("Cancelled");
        }
        synchronized boolean active() { return !Set.of("FINISHED", "FAILED", "CANCELLED").contains(state); }

        synchronized void control(String action) {
            if (!active()) return;
            switch (action) {
                case "pause" -> { if (!state.equals("NEEDS_FILE")) state = "PAUSED"; }
                case "resume" -> { if (state.equals("PAUSED")) state = "RUNNING"; }
                case "cancel" -> { state = "CANCELLED"; ended = Instant.now().getEpochSecond(); }
                default -> throw new IllegalArgumentException("Invalid download action");
            }
            notifyAll();
        }

        private record RequiredFile(Path target, String algorithm, String digest) {}

        synchronized void awaitFile(Path target, String name, String page, String algorithm, String hash) throws IOException {
            check();
            required = new RequiredFile(target,algorithm,hash);
            detail = name;
            filePage = page;
            state = "NEEDS_FILE";
            while (state.equals("NEEDS_FILE")) {
                try { wait(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new InterruptedIOException(); }
            }
            check();
        }

        void supplyFile(Path source) throws Exception {
            RequiredFile pending;
            synchronized (this) {
                pending = required;
                if (!state.equals("NEEDS_FILE") || pending == null) throw new IOException("No file requested");
            }
            Files.createDirectories(pending.target.getParent());
            Path copy = Files.createTempFile(pending.target.getParent(),".import-",".tmp");
            try {
                var hash = MessageDigest.getInstance(pending.algorithm);
                try (var in = new java.security.DigestInputStream(Files.newInputStream(source),hash)) {
                    Files.copy(in, copy, StandardCopyOption.REPLACE_EXISTING);
                }
                if (!HexFormat.of().formatHex(hash.digest()).equalsIgnoreCase(pending.digest))
                    throw new IOException("Checksum mismatch: "+source.getFileName());
                synchronized (this) {
                    if (required != pending || !state.equals("NEEDS_FILE")) throw new IOException("File request expired");
                    Files.move(copy,pending.target,StandardCopyOption.REPLACE_EXISTING);
                    bytes += Files.size(pending.target);
                    required = null; detail = ""; filePage = ""; state = "RUNNING"; notifyAll();
                }
            } finally { Files.deleteIfExists(copy); }
        }

        void run() {
            try {
                synchronized (this) { check(); state = "RUNNING"; }
                PackInstaller.install(this);
            } catch (Exception e) {
                synchronized (this) {
                    if (!state.equals("CANCELLED")) { state = "FAILED"; ended = Instant.now().getEpochSecond(); detail = Objects.toString(e.getMessage(), e.getClass().getSimpleName()); }
                }
            }
        }
    }

    public static synchronized Status start(String source, String project, String version, String name, Path root) {
        if (!Set.of("nex","modrinth","curseforge").contains(source) || project.isBlank() || version.isBlank())
            throw new IllegalArgumentException("Choose a pack version");
        for (var job : jobs.values())
            if (job.active() && job.root.equals(root) && job.source.equals(source) && job.project.equals(project) && job.version.equals(version)) return job.status();
        var job = new Job(source, project, version, name, root);
        jobs.put(job.id, job);
        workers.execute(job::run);
        return job.status();
    }

    public static synchronized Status retry(String id) {
        var job = jobs.get(id);
        if (job == null || job.active() || job.status().state().equals("FINISHED")) throw new IllegalStateException("Installation cannot be retried");
        return start(job.source,job.project,job.version,job.name,job.root);
    }

    public static synchronized boolean hasActive() { return jobs.values().stream().anyMatch(Job::active); }

    public static synchronized List<Status> list() { return jobs.values().stream().map(Job::status).toList(); }
    public static void supply(String id, Path selectedFile) throws Exception {
        Job job;
        synchronized (PackJobs.class) { job = jobs.get(id); }
        if (job == null) throw new IOException("Unknown installation");
        job.supplyFile(selectedFile);
    }

    public static synchronized boolean control(String id, String action) {
        var job = jobs.get(id);
        if (job == null) return false;
        job.control(action);
        return true;
    }
}
