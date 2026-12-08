package com.zyneonstudios.apex.nexapp.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zyneonstudios.apex.nexapp.downloads.Download;
import com.zyneonstudios.apex.nexapp.events.DownloadEndEvent;
import com.zyneonstudios.apex.nexapp.launchprocess.InstanceLaunchService;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.search.curseforge.CurseForgeIntegration;
import com.zyneonstudios.apex.nexapp.search.modrinth.ModrinthIntegration;
import com.zyneonstudios.apex.nexapp.search.zyndex.ZyndexIntegration;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import static com.zyneonstudios.apex.nexapp.search.CatalogGateway.*;

public final class CatalogInstall {
    public record Dependency(String id, String url) {}
    public record Release(String id, String name, List<String> games, List<String> loaders, List<Dependency> dependencies) {}
    public record Releases(List<Release> items, boolean more) {}
    public record Install(String source, String id, String type, String release, String instance) {}
    private static final Set<String> PREPARING = ConcurrentHashMap.newKeySet();
    private static final int PAGE_SIZE = 30;

    public static Releases releases(String source, String id, String type, String key, int page,
                                   List<String> versions, List<String> loaders) {
        validateId(source, id);
        if (!CLASSES.containsKey(type) || page < 0 || page > 330 || versions.size() > 4 || !LOADERS.keySet().containsAll(loaders))
            throw bad("Invalid release filter.");
        if (source.equals("nex")) {
            var p = CatalogSearch.index().getInstancesById().get(id);
            if (p == null) throw bad("NEX project no longer exists.");
            return new Releases(page > 0 ? List.of() : List.of(new Release(p.getVersion(), p.getVersion(), List.of(p.getMinecraftVersion()),
                    List.of(CatalogSearch.loader(p)), List.of())), false);
        }
        LocalInstance target = key == null || key.isBlank() ? null : target(key);
        Map<String, Object> params = new HashMap<>();
        boolean cf = source.equals("curseforge");
        if (target != null) {
            String game = target.getInstance().getMinecraftVersion();
            String loader = CatalogSearch.loader(target.getInstance());
            if (type.equals("mod") && !LOADERS.containsKey(loader)) return new Releases(List.of(), false);
            versions = List.of(game);
            loaders = type.equals("mod") ? List.of(loader) : List.of();
        }
        if (cf) {
            if (versions.size() == 1) params.put("gameVersion", versions.getFirst());
            if (loaders.size() == 1) params.put("modLoaderType", LOADERS.get(loaders.getFirst()));
        } else {
            if (!versions.isEmpty()) params.put("game_versions", JSON.valueToTree(versions));
            if (!loaders.isEmpty()) params.put("loaders", JSON.valueToTree(loaders));
        }
        int offset = page * PAGE_SIZE;
        if (cf) {
            params.put("index", offset);
            params.put("pageSize", PAGE_SIZE);
        }
        JsonNode response = read(source, cf ? "mods/" + id + "/files" : "project/" + id + "/version", params);
        JsonNode rows = cf ? response.path("data") : response;
        List<Release> items = new ArrayList<>();
        for (int i = cf ? 0 : offset; i < rows.size() && (cf || i < offset + PAGE_SIZE); i++) {
            JsonNode row = rows.get(i);
            if (cf && (!row.path("isAvailable").asBoolean(true) || row.path("downloadUrl").asText("").isBlank())) continue;
            Release release = release(source, row);
            if ((versions.isEmpty() || !Collections.disjoint(release.games, versions))
                    && (loaders.isEmpty() || !Collections.disjoint(release.loaders, loaders))) items.add(release);
        }
        int total = cf ? response.path("pagination").path("totalCount").asInt() : rows.size();
        return new Releases(items, offset + PAGE_SIZE < total);
    }

    private static Release release(String source, JsonNode row) {
        boolean cf = source.equals("curseforge");
        List<String> tags = strings(row.path(cf ? "gameVersions" : "game_versions"), null);
        List<String> loaders = cf ? tags.stream().map(t -> t.toLowerCase(Locale.ROOT)).filter(LOADERS::containsKey).toList()
                : strings(row.path("loaders"), null);
        List<Dependency> deps = new ArrayList<>();
        for (var dep : row.path("dependencies")) {
            if (cf ? dep.path("relationType").asInt() != 3 : !"required".equals(dep.path("dependency_type").asText())) continue;
            String id = dep.path(cf ? "modId" : "project_id").asText("");
            if (!id.isEmpty()) deps.add(new Dependency(id, (cf ? "https://www.curseforge.com/projects/" : "https://modrinth.com/project/") + id));
        }
        return new Release(row.path("id").asText(), row.path(cf ? "displayName" : "name").asText(), tags, loaders, deps);
    }

    private static boolean compatible(Release release, LocalInstance instance, String type) {
        if (instance == null) return true;
        return release.games.contains(instance.getInstance().getMinecraftVersion())
                && (!type.equals("mod") || release.loaders.contains(CatalogSearch.loader(instance.getInstance())));
    }

    private static LocalInstance target(String key) {
        var target = NEXApplication.getInstance().getInstanceManager().getInstanceByKey(key);
        if (target == null) throw bad("Select an existing library instance.");
        return target;
    }

    public static String install(Install request) throws IOException {
        if (request.source == null || request.type == null || !CLASSES.containsKey(request.type)) throw bad("Invalid project.");
        validateId(request.source, request.id);
        validateId(request.source, request.release);
        String identity = List.of(request.source, request.id, Objects.toString(request.instance, "")).toString();
        if (!PREPARING.add(identity)) throw new ResponseStatusException(HttpStatus.CONFLICT, "This installation is already in progress.");
        try {
            return prepare(request);
        } finally {
            PREPARING.remove(identity);
        }
    }

    private static String prepare(Install r) throws IOException {
        var app = NEXApplication.getInstance();
        File library = new File(app.getLocalSettings().getDefaultMinecraftPath());
        if (r.source.equals("nex")) {
            var pack = CatalogSearch.index().getInstancesById().get(r.id);
            if (pack == null || !r.type.equals("modpack") || !r.release.equals(pack.getVersion())) throw bad("Unknown NEX release.");
            ZyndexIntegration.enqueue(pack, library);
            return "Installation submitted. Follow its progress in Downloads.";
        }
        boolean cf = r.source.equals("curseforge");
        String path = (cf ? "mods/" : "project/") + r.id;
        JsonNode project = read(r.source, path, Map.of());
        JsonNode row = read(r.source, cf ? path + "/files/" + r.release : "version/" + r.release, Map.of());
        if (cf) {
            project = project.path("data");
            row = row.path("data");
        }
        if (!r.id.equals(row.path(cf ? "modId" : "project_id").asText())
                || (cf ? CLASSES.get(r.type) != project.path("classId").asInt() : !r.type.equals(project.path("project_type").asText())))
            throw bad("This release does not belong to the selected project.");
        if (r.type.equals("modpack")) {
            if (cf) CurseForgeIntegration.installModpack(library, Integer.parseInt(r.id), Integer.parseInt(r.release));
            else ModrinthIntegration.installModpack(library, r.id, r.release);
            return "Installation submitted. Follow its progress in Downloads.";
        }
        LocalInstance instance = target(r.instance);
        Release release = release(r.source, row);
        if (!compatible(release, instance, r.type)) throw bad("This release is incompatible with the selected instance.");
        JsonNode file = row;
        String hash = "";
        if (cf) {
            for (var h : file.path("hashes")) if (h.path("algo").asInt() == 1) hash = h.path("value").asText();
        } else {
            file = row.path("files").path(0);
            for (var f : row.path("files")) if (f.path("primary").asBoolean()) { file = f; break; }
            hash = file.path("hashes").path("sha1").asText();
        }
        String filename = file.path(cf ? "fileName" : "filename").asText();
        String extension = r.type.equals("mod") ? ".jar" : ".zip";
        if (filename.isBlank() || filename.contains("/") || filename.contains("\\") || filename.contains(":") ||
                !filename.toLowerCase(Locale.ROOT).endsWith(extension)) throw bad("The selected file has an unsupported format.");
        String url = file.path(cf ? "downloadUrl" : "url").asText("");
        if (!url.startsWith("https://")) throw bad("The publisher has not made this file available to launchers.");
        String folder = switch (r.type) { case "mod" -> "mods"; case "resourcepack" -> "resourcepacks"; default -> "shaderpacks"; };
        Path root = Path.of(instance.getPath()).toRealPath();
        Path destination = PackFiles.child(root, folder + "/" + filename);
        if (Files.exists(destination)) throw new ResponseStatusException(HttpStatus.CONFLICT, "This file is already installed.");
        if (InstanceLaunchService.status(instance).busy()) throw bad("Close Minecraft before installing a resource.");
        var downloadUrl = PackFiles.downloadUri(url).toURL();
        Path temp = Files.createTempFile(root, ".nex-download-", ".part");
        String title = project.path(cf ? "name" : "title").asText();
        Download download = new Download(title, downloadUrl, temp);
        String expectedHash = hash;
        download.setFinishEvent(new DownloadEndEvent(download) {
            public boolean onFinish() {
                try {
                    if (!expectedHash.isEmpty()) PackInstallation.verify(temp, "SHA-1", expectedHash);
                    synchronized (InstanceLaunchService.class) {
                        var current = target(r.instance);
                        if (!Path.of(current.getPath()).toRealPath().equals(root) || InstanceLaunchService.status(current).busy())
                            throw new IOException("The instance changed or is running. Close Minecraft and try again.");
                        Files.createDirectories(destination.getParent());
                        if (!destination.getParent().toRealPath().startsWith(root)) throw new IOException("Invalid resource directory.");
                        Files.move(temp, destination);
                        try {
                            saveMetadata(current, r, title, release.name, folder + "/" + filename);
                        } catch (Exception e) {
                            Files.deleteIfExists(destination);
                            throw e;
                        }
                        current.reloadContents();
                    }
                    return true;
                } catch (Exception e) {
                    throw new IllegalStateException(e.getMessage(), e);
                }
            }
        });
        download.setFailEvent(new DownloadEndEvent(download) {
            public boolean onFinish() { return temp.toFile().delete() || !Files.exists(temp); }
        });
        app.getDownloadManager().addDownload(download);
        return "Added to Downloads for " + instance.getInstance().getName() + ".";
    }

    private static void saveMetadata(LocalInstance local, Install r, String title, String version, String path) throws IOException {
        Path meta = Path.of(local.getPath(), "zyneonContents.json");
        if (Files.isSymbolicLink(meta)) throw new IOException("Invalid resource metadata path.");
        ObjectNode data = Files.exists(meta) ? (ObjectNode) JSON.readTree(meta.toFile()) : JSON.createObjectNode();
        var entries = data.withArray("contents");
        for (int i = entries.size() - 1; i >= 0; i--) if (path.equals(entries.get(i).path("path").asText())) entries.remove(i);
        entries.addObject().put("id_or_slug", r.id).put("name", title).put("version", version)
                .put("versionId", r.release).put("path", path).put("link", r.source);
        Path staged = Files.createTempFile(meta.getParent(), ".contents-", ".json");
        try {
            JSON.writeValue(staged.toFile(), data);
            Files.move(staged, meta, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(staged); }
    }

}
