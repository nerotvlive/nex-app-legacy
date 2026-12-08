package com.zyneonstudios.apex.nexapp.web;

import com.zyneonstudios.apex.nexapp.downloads.Download;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.UUID;
import static com.zyneonstudios.apex.nexapp.downloads.DownloadManager.DownloadState.*;

@RestController
@RequestMapping("/api/downloads")
public class DownloadsController {
    public record Transfer(String id, String name, String state, int percent, long bytes, long size,
                           double speed, boolean canPause, String error) {
        Transfer(Download d) {
            this(d.getId(), d.getName(), d.getState().name(), (int)d.getPercent(), d.getLastBytesRead(),
                    d.getSizeBytes(), d.getSpeedMbps(), d.canPause(), d.getError());
        }
    }

    @GetMapping
    public List<Transfer> downloads() {
        return NEXApplication.getInstance().getDownloadManager().getDownloads().values().stream().map(Transfer::new).toList().reversed();
    }

    @PostMapping("/{id}/{action}")
    public Transfer control(@PathVariable UUID id, @PathVariable String action) {
        Download task = NEXApplication.getInstance().getDownloadManager().getDownloads().get(id);
        if (task == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Download not found");
        synchronized (task) {
            switch (action) {
                case "pause" -> {
                    if (task.getState() != RUNNING || !task.canPause()) throw conflict();
                    task.pause();
                }
                case "resume" -> { if (!task.resume()) throw conflict(); }
                case "cancel" -> {
                    if (task.isFinished()) throw conflict();
                    task.cancel();
                }
                default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            return new Transfer(task);
        }
    }

    private ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "The download state has changed. Try again.");
    }
}
