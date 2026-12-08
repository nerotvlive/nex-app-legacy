package com.zyneonstudios.apex.nexapp.search.modrinth;

import com.google.gson.*;
import com.zyneonstudios.apex.nexapp.search.PackFiles;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.InstanceJsonStorage;
import com.zyneonstudios.apex.nexapp.search.PackInstallation;
import com.zyneonstudios.nexus.instance.ZynstanceBuilder;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.ArrayList;

public class ModrinthIntegration {
    private static JsonElement read(String endpoint) throws IOException {
        var connection = URI.create("https://api.modrinth.com/v2/" + endpoint).toURL().openConnection();
        connection.setRequestProperty("User-Agent", "ZyneonStudios/NEX-App (github.com/nerotvlive/nex-app-legacy)");
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(15000);
        try (var in = new InputStreamReader(connection.getInputStream(), java.nio.charset.StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in);
        }
    }

    public static void installModpack(File library, String projectId, String versionId) {
        if (!projectId.matches("[A-Za-z0-9_-]+") || !versionId.matches("[A-Za-z0-9]+")) throw new IllegalArgumentException("Invalid Modrinth ID");
        try {
            var url = URI.create("https://modrinth.com/modpack/" + projectId);
            new PackInstallation("Modrinth · " + projectId, url, library, (job, unpacked, instance) -> {
                var project = read("project/" + projectId).getAsJsonObject();
                var version = read("version/" + versionId).getAsJsonObject();
                if (!project.get("id").equals(version.get("project_id")) || !"modpack".equals(project.get("project_type").getAsString())) {
                    throw new IOException("Selected version does not belong to this modpack");
                }
                var files = version.getAsJsonArray("files");
                var pack = files.asList().stream().map(JsonElement::getAsJsonObject)
                        .filter(f -> f.get("filename").getAsString().endsWith(".mrpack"))
                        .sorted((a,b) -> Boolean.compare(b.get("primary").getAsBoolean(), a.get("primary").getAsBoolean()))
                        .findFirst().orElseThrow(() -> new IOException("Version has no .mrpack file"));
                Path archive = unpacked.resolveSibling("package.mrpack");
                job.fetch(pack.get("url").getAsString(), archive);
                verify(archive, pack);
                PackFiles.extractZip(archive, unpacked);
                JsonObject index = JsonParser.parseString(Files.readString(unpacked.resolve("modrinth.index.json"))).getAsJsonObject();
                var entries = index.getAsJsonArray("files").asList().stream().map(JsonElement::getAsJsonObject)
                        .filter(f -> !f.has("env") || !"unsupported".equals(f.getAsJsonObject("env").get("client").getAsString())).toList();
                job.setTotalFiles(1 + entries.size());
                var contents = new JsonArray();
                job.installFiles(entries, entry -> {
                    String relative = entry.get("path").getAsString();
                    Path target = PackFiles.child(instance, relative);
                    var mirrors = entry.getAsJsonArray("downloads");
                    if (mirrors.isEmpty()) throw new IOException("No download for " + relative);
                    job.fetch(mirrors.get(0).getAsString(), target);
                    verify(target, entry);
                    var item = new JsonObject();
                    item.addProperty("path", relative);
                    item.addProperty("name", target.getFileName().toString());
                    item.addProperty("id_or_slug", target.getFileName().toString());
                    item.addProperty("author", "");
                    item.addProperty("version", "");
                    item.addProperty("versionId", "");
                    item.addProperty("link", "modrinth");
                    return item;
                }).forEach(contents::add);
                PackFiles.applyOverrides(unpacked, "overrides", instance);
                PackFiles.applyOverrides(unpacked, "client-overrides", instance);
                var builder = new ZynstanceBuilder(new InstanceJsonStorage(instance.resolve("zyneonInstance.json").toFile()));
                builder.setId("modrinth-" + project.get("id").getAsString());
                builder.setHidden(false);
                builder.setName(project.get("title").getAsString());
                builder.setSummary(project.get("description").getAsString());
                builder.setDescription(project.get("body").getAsString());
                builder.setVersion(index.get("versionId").getAsString());
                if (project.has("icon_url") && !project.get("icon_url").isJsonNull()) builder.setIconUrl(project.get("icon_url").getAsString());
                var tags = new ArrayList<String>();
                project.getAsJsonArray("categories").forEach(tag -> tags.add(tag.getAsString()));
                tags.add("modrinth");
                builder.setTags(tags);
                var deps = index.getAsJsonObject("dependencies");
                builder.setMinecraftVersion(deps.get("minecraft").getAsString());
                for (var entry : deps.entrySet()) PackFiles.setLoader(builder, entry.getKey(), entry.getValue().getAsString());
                builder.setOriginUrl("local");
                builder.setDownloadUrl("modrinth");
                builder.createFile();
                var manifest = new JsonObject();
                manifest.add("contents", contents);
                Files.writeString(instance.resolve("zyneonContents.json"), manifest.toString());
                return project.get("slug").getAsString();
            }).enqueue();
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }

    private static void verify(Path file, JsonObject metadata) throws Exception {
        var hashes = metadata.getAsJsonObject("hashes");
        if (hashes.has("sha512")) PackInstallation.verify(file, "SHA-512", hashes.get("sha512").getAsString());
        else PackInstallation.verify(file, "SHA-1", hashes.get("sha1").getAsString());
    }
}
