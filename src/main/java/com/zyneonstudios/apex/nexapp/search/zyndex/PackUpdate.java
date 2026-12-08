package com.zyneonstudios.apex.nexapp.search.zyndex;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Installs a fully downloaded pack while retaining player data and the previous files until commit. */
final class PackUpdate {
    private static final Set<String> USER_FILES = Set.of("saves", "screenshots", "servers.dat", "servers.dat_old",
            "options.txt", "optionsof.txt", "zyneonsettings.json");

    private record Change(Path destination, Path previous) {}

    static void apply(Path staged, Path destination, Path backup) throws IOException {
        var changed = new ArrayList<Change>();
        try {
            // A new release may intentionally contain no mods.
            Files.createDirectories(staged.resolve("mods"));
            try (var entries = Files.list(staged)) {
                for (Path entry : entries.toList()) {
                    String name = entry.getFileName().toString();
                    if (USER_FILES.contains(name.toLowerCase(Locale.ROOT))) continue;
                    merge(entry, destination.resolve(name), backup.resolve(name), changed, name.equalsIgnoreCase("mods"));
                }
            }
        } catch (IOException | RuntimeException failure) {
            for (Change change : changed.reversed()) {
                try {
                    // Move the new file or tree out of the way, without following local links.
                    if (Files.exists(change.destination(), NOFOLLOW_LINKS)) {
                        Files.move(change.destination(), backup.resolve("rollback-" + java.util.UUID.randomUUID()));
                    }
                    if (change.previous() != null) Files.move(change.previous(), change.destination());
                } catch (IOException rollback) {
                    failure.addSuppressed(rollback);
                }
            }
            throw failure;
        }
    }

    private static void merge(Path src, Path dest, Path previous, List<Change> changed, boolean replaceDirectory) throws IOException {
        if (Files.isSymbolicLink(src) || Files.isSymbolicLink(dest)) throw new IOException("Unexpected link: " + dest);
        if (!replaceDirectory && Files.isDirectory(src, NOFOLLOW_LINKS) && Files.isDirectory(dest, NOFOLLOW_LINKS)) {
            try (var children = Files.list(src)) {
                for (var child : children.toList()) {
                    String name = child.getFileName().toString();
                    merge(child, dest.resolve(name), previous.resolve(name), changed, false);
                }
            }
        } else {
            Path saved = null;
            if (Files.exists(dest, NOFOLLOW_LINKS)) {
                Files.createDirectories(previous.getParent());
                LocalInstance.moveFile(dest, previous);
                saved = previous;
            }
            changed.add(new Change(dest, saved));
            LocalInstance.moveFile(src, dest);
        }
    }
}
