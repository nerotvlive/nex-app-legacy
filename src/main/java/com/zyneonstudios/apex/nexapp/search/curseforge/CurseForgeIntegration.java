package com.zyneonstudios.apex.nexapp.search.curseforge;

import com.google.gson.*;
import com.zyneonstudios.apex.nexapp.Main;
import com.zyneonstudios.apex.nexapp.search.PackFiles;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.InstanceJsonStorage;
import com.zyneonstudios.apex.nexapp.search.PackInstallation;
import com.zyneonstudios.nexus.instance.ZynstanceBuilder;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;

public class CurseForgeIntegration {
    private static final String API_KEY = loadToken();

    private static String loadToken() {
        String env = System.getenv("CURSEFORGE_API_KEY");
        if (env != null && !env.isBlank()) return env.trim();
        try (var stream = CurseForgeIntegration.class.getResourceAsStream("/nexus.json")) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().get("curseforgeToken").getAsString();
        } catch (Exception ex) { return ""; }
    }

    public static boolean isConfigured() {
        return !API_KEY.isBlank() && !API_KEY.startsWith("${");
    }

    public static String accessAPI(String url) {
        HttpURLConnection connection = null;
        try {
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme()) || !"api.curseforge.com".equals(uri.getHost()) || uri.getPort() != -1) {
                throw new IOException("Invalid CurseForge endpoint");
            }
            if (!isConfigured()) throw new IOException("CurseForge API key is missing");
            connection = (HttpURLConnection)uri.toURL().openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("x-api-key", API_KEY);
            if (connection.getResponseCode() != 200) throw new IOException("CurseForge returned HTTP " + connection.getResponseCode());
            try (var in = connection.getInputStream()) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
        } catch (Exception ex) {
            Main.getLogger().err(ex.getMessage());
            return null;
        } finally { if (connection != null) connection.disconnect(); }
    }

    private static JsonObject metadata(String path) throws IOException {
        String body = accessAPI("https://api.curseforge.com/v1/mods/" + path);
        if (body == null) throw new IOException("Could not retrieve CurseForge file or project " + path);
        return JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("data");
    }

    private static void fetchFile(PackInstallation job, JsonObject file, Path path) throws Exception {
        if (!file.has("downloadUrl") || file.get("downloadUrl").isJsonNull()) {
            throw new IOException("Automatic download unavailable for " + file.get("fileName").getAsString());
        }
        job.fetch(file.get("downloadUrl").getAsString(), path);
        if (file.has("hashes")) {
            for (var hash : file.getAsJsonArray("hashes")) {
                var value = hash.getAsJsonObject();
                if (value.get("algo").getAsInt() == 1) PackInstallation.verify(path, "SHA-1", value.get("value").getAsString());
            }
        }
    }

    public static void installModpack(File library, int projectId, int versionId) {
        try {
            new PackInstallation("CurseForge · " + projectId, URI.create("https://www.curseforge.com"), library, (job, unpacked, instance) -> {
                var project = metadata(Integer.toString(projectId));
                if (project.get("classId").getAsInt() != 4471) throw new IOException("The selected project is not a modpack");
                var pack = metadata(projectId + "/files/" + versionId);
                Path archive = unpacked.resolveSibling("package.zip");
                fetchFile(job, pack, archive);
                PackFiles.extractZip(archive, unpacked);
                var manifest = JsonParser.parseString(Files.readString(unpacked.resolve("manifest.json"))).getAsJsonObject();
                var contents = new JsonArray();
                var files = manifest.getAsJsonArray("files");
                job.setTotalFiles(1 + files.size());
                job.installFiles(files.asList(), entry -> {
                    var item = entry.getAsJsonObject();
                    int id = item.get("projectID").getAsInt(), fileId = item.get("fileID").getAsInt();
                    var resource = metadata(Integer.toString(id));
                    var file = metadata(id + "/files/" + fileId);
                    String folder = switch (resource.get("classId").getAsInt()) {
                        case 5 -> "plugins";
                        case 12 -> "resourcepacks";
                        case 17 -> "saves";
                        case 6552 -> "shaderpacks";
                        case 6945 -> "datapacks";
                        default -> "mods";
                    };
                    String relative = folder + "/" + file.get("fileName").getAsString();
                    fetchFile(job, file, PackFiles.child(instance, relative));
                    var content = new JsonObject();
                    content.addProperty("path", relative);
                    content.add("name", resource.get("name"));
                    content.addProperty("id_or_slug", Integer.toString(id));
                    content.addProperty("versionId", Integer.toString(fileId));
                    content.add("version", file.get("displayName"));
                    var authors = resource.getAsJsonArray("authors");
                    content.addProperty("author", authors.isEmpty() ? "" : authors.get(0).getAsJsonObject().get("name").getAsString());
                    content.addProperty("link", "curseforge");
                    return content;
                }).forEach(contents::add);
                PackFiles.applyOverrides(unpacked, manifest.has("overrides") ? manifest.get("overrides").getAsString() : "overrides", instance);
                var builder = new ZynstanceBuilder(new InstanceJsonStorage(instance.resolve("zyneonInstance.json").toFile()));
                builder.setId("curseforge-" + projectId);
                builder.setHidden(false);
                builder.setName(project.get("name").getAsString());
                builder.setVersion(pack.get("displayName").getAsString());
                builder.setSummary(project.get("summary").getAsString());
                builder.setDescription(project.get("summary").getAsString());
                if (project.has("logo") && !project.get("logo").isJsonNull()) builder.setIconUrl(project.getAsJsonObject("logo").get("url").getAsString());
                var authors = new ArrayList<String>();
                project.getAsJsonArray("authors").forEach(a -> authors.add(a.getAsJsonObject().get("name").getAsString()));
                builder.setAuthors(authors);
                var tags = new ArrayList<String>();
                project.getAsJsonArray("categories").forEach(c -> tags.add(c.getAsJsonObject().get("name").getAsString()));
                tags.add("curseforge");
                builder.setTags(tags);
                var minecraft = manifest.getAsJsonObject("minecraft");
                builder.setMinecraftVersion(minecraft.get("version").getAsString());
                for (var entry : minecraft.getAsJsonArray("modLoaders")) {
                    var loader = entry.getAsJsonObject();
                    if (loader.get("primary").getAsBoolean()) {
                        String[] version = loader.get("id").getAsString().split("-", 2);
                        if (version.length == 2) PackFiles.setLoader(builder, version[0], version[1]);
                    }
                }
                builder.setDownloadUrl("curseforge");
                builder.setOriginUrl("local");
                builder.createFile();
                var result = new JsonObject();
                result.add("contents", contents);
                Files.writeString(instance.resolve("zyneonContents.json"), result.toString());
                return project.get("slug").getAsString();
            }).enqueue();
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
}
