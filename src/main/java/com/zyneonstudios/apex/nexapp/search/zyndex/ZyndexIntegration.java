package com.zyneonstudios.apex.nexapp.search.zyndex;

import com.zyneonstudios.apex.nexapp.downloads.Download;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.search.PackFiles;
import com.zyneonstudios.apex.nexapp.search.PackInstallation;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import com.zyneonstudios.nexus.instance.Instance;
import com.zyneonstudios.nexus.instance.ReadableZynstance;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public class ZyndexIntegration {

    private static final Logger log = LoggerFactory.getLogger(ZyndexIntegration.class);

    public static boolean update(LocalInstance localInstance) {
        String location = localInstance.getInstance().getLocation();
        if (location == null || !location.startsWith("https://")) return false;
        Path temp = null;
        boolean keepBackup = false;
        try {
            var remote = new ReadableZynstance(location);
            if (!Objects.equals(remote.getId(), localInstance.getInstance().getId())
                    || Objects.equals(remote.getVersion(), localInstance.getInstance().getVersion())) return false;
            Path destination = Path.of(localInstance.getPath()).toRealPath();
            temp = Files.createTempDirectory(destination.getParent(), ".nex-update-");
            Path staged = Files.createDirectory(temp.resolve("pack"));
            if (!installInstance(remote, staged.toFile())) throw new IOException("Update download failed");
            PackUpdate.apply(staged, destination, Files.createDirectory(temp.resolve("previous")));
            return true;
        } catch (Exception e) {
            keepBackup = e.getSuppressed().length != 0;
            if (keepBackup) throw new IllegalStateException("Could not restore the previous pack. Backup: " + temp, e);
            log.warn("Could not update {}. Using the installed version.", localInstance.getInstance().getName(), e);
            return false;
        } finally {
            if (temp != null && !keepBackup) FileUtils.deleteQuietly(temp.toFile());
        }
    }

    public static boolean install(Instance instance, Path installDirPath) {
        return install(instance,installDirPath.toString());
    }

    public static boolean install(Instance instance, String installDirPathString) {
        return install(instance,new File(installDirPathString));
    }

    public static boolean install(Instance instance, File installDir) {
        try {
            var job = enqueue(instance, installDir);
            while (!job.isFinished()) Thread.sleep(200);
            return job.getState() == com.zyneonstudios.apex.nexapp.downloads.DownloadManager.DownloadState.FINISHED;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public static PackInstallation enqueue(Instance instance, File library) {
        try {
            var job = new PackInstallation(instance.getName(), PackFiles.downloadUri(instance.getLocation()), library,
                    (download, unpacked, staged) -> {
                        Path archive = unpacked.resolve("pack.zip");
                        download.setTotalFiles(1);
                        download.fetch(instance.getDownloadUrl(), archive);
                        PackFiles.extractZip(archive, staged);
                        Files.writeString(staged.resolve("zyneonInstance.json"), instance.getJson());
                        return instance.getId();
                    });
            job.enqueue();
            return job;
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }

    private static boolean installInstance(Instance instance, File directory) {
        Path archive = null;
        try {
            archive = Files.createTempFile(Path.of(NEXApplication.getInstance().getWorkingPath(), "temp"), "update-", ".zip");
            var download = new Download(instance.getName(), PackFiles.downloadUri(instance.getDownloadUrl()).toURL(), archive);
            NEXApplication.getInstance().getDownloadManager().addDownload(download);
            while (!download.isFinished()) Thread.sleep(200);
            if (download.getState() != com.zyneonstudios.apex.nexapp.downloads.DownloadManager.DownloadState.FINISHED) return false;
            PackFiles.extractZip(archive, directory.toPath());
            Files.writeString(directory.toPath().resolve("zyneonInstance.json"), instance.getJson());
            return true;
        } catch (Exception ex) {
            log.warn("Could not install {}", instance.getName(), ex);
            return false;
        } finally {
            if (archive != null) FileUtils.deleteQuietly(archive.toFile());
        }
    }

    public static synchronized File getInstallDir(File parent, String id) {
        try {
            Files.createDirectories(parent.toPath());
            return Files.createDirectory(PackFiles.destination(parent.toPath(), id)).toFile();
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
}