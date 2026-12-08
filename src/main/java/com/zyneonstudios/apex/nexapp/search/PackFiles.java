package com.zyneonstudios.apex.nexapp.search;

import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.UUID;
import java.util.zip.*;

public final class PackFiles {
    private PackFiles() {}

    public static void setLoader(com.zyneonstudios.nexus.instance.ZynstanceBuilder builder, String loader, String version) {
        switch (loader) {
            case "fabric-loader", "fabric" -> { loader = "fabric"; builder.setFabricVersion(version); }
            case "quilt-loader", "quilt" -> { loader = "quilt"; builder.setQuiltVersion(version); }
            case "forge" -> builder.setForgeVersion(version);
            case "neoforge" -> builder.setNeoForgeVersion(version);
            default -> { return; }
        }
        builder.setMetaProperty("modloader", loader);
    }

    public static Path child(Path root, String name) throws IOException {
        Path base = root.toFile().getCanonicalFile().toPath();
        String normalized = name.replace('\\', '/');
        if (normalized.isBlank() || normalized.startsWith("/") || normalized.contains(":")
                || java.util.Arrays.asList(normalized.split("/")).contains("..")) throw new IOException("Invalid pack path: " + name);
        Path file = base.resolve(normalized).toFile().getCanonicalFile().toPath();
        if (file.equals(base) || !file.startsWith(base)) throw new IOException("Invalid pack path: " + name);
        if (file.getFileName().toString().equalsIgnoreCase("zyneonSettings.json")) {
            throw new IOException("Pack includes local launcher settings");
        }
        return file;
    }

    public static void extractZip(Path archive, Path dest) throws IOException {
        Files.createDirectories(dest);
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory() && entry.getName().matches("(\\./?)+")) continue;
                Path file = child(dest, entry.getName());
                if (entry.isDirectory()) Files.createDirectories(file);
                else {
                    Files.createDirectories(file.getParent());
                    Files.copy(zip, file, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    public static void applyOverrides(Path unpacked, String folder, Path dest) throws IOException {
        Path source = child(unpacked, folder);
        if (!Files.isDirectory(source)) return;
        try (var entries = Files.walk(source)) {
            for (Path entry : entries.filter(Files::isRegularFile).toList()) {
                Path target = child(dest, source.relativize(entry).toString());
                Files.createDirectories(target.getParent());
                Files.copy(entry, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    public static URI downloadUri(String address) {
        URI uri = URI.create(address);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) throw new IllegalArgumentException("Invalid download URL");
        return uri;
    }

    public static Path destination(Path parent, String slug) throws IOException {
        String name = slug.replaceAll("[^a-zA-Z0-9._-]", "-");
        if (name.isBlank() || name.startsWith(".")) name = "instance-" + name;
        Path candidate = child(parent, name);
        while (Files.exists(candidate)) candidate = child(parent, name + "-" + UUID.randomUUID().toString().substring(0, 8));
        return candidate;
    }
}
