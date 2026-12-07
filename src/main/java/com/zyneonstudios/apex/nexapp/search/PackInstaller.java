package com.zyneonstudios.apex.nexapp.search;

import com.google.gson.*;
import com.zyneonstudios.apex.nexapp.launchprocess.MinecraftVersionUtils;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.nexus.instance.ZynstanceBuilder;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.InstanceFiles;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import com.zyneonstudios.nexus.instance.Zynstance;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.ZipFile;

import static com.zyneonstudios.apex.nexapp.search.PackCatalog.*;

public final class PackInstaller {
    static void install(PackJobs.Job job) throws Exception {
        Path root = job.root.toAbsolutePath().normalize();
        Path scratch = Files.createDirectories(root.resolve(".nex-install"));
        if (Files.isSymbolicLink(scratch)) throw new IOException("Invalid installation folder");
        Path temp = Files.createTempDirectory(scratch, "pack-");
        try {
            Path dir = Files.createDirectory(temp.resolve("instance"));
            Path archive = temp.resolve("pack.zip");
            switch (job.source) {
                case "modrinth" -> installModrinth(job, dir, archive);
                case "curseforge" -> installCurseForge(job, dir, archive);
                case "nex" -> installNex(job, dir, archive);
                default -> throw new IOException("Unknown pack source");
            }
            var manager = NEXApplication.getInstance().getInstanceManager();
            synchronized (job) {
                job.check();
                synchronized (manager) {
                    String base = job.source + "-" + job.project.replaceAll("[^A-Za-z0-9_-]", "-");
                    Path target = root.resolve(base);
                    for (int n = 2; Files.exists(target, LinkOption.NOFOLLOW_LINKS); n++) target = root.resolve(base + "-" + n);
                    InstanceFiles.move(dir, target);
                    job.path = target.toString().replace('\\','/') + "/";
                    job.ended = java.time.Instant.now().getEpochSecond();
                    job.state = "FINISHED";
                }
            }
        } finally { cleanScratch(temp); }
    }

    private static void cleanScratch(Path temp) {
        try { InstanceFiles.delete(temp); }
        catch (IOException e) { NEXApplication.getLogger().err("Could not clean installation folder " + temp); }
    }

    static void installNex(PackJobs.Job job, Path dir, Path archive) throws Exception {
        var instance = NEXApplication.getInstance().getNEX().getInstancesById().get(job.project);
        if (instance == null || !Objects.equals(job.version,instance.getVersion())) throw new IOException("NEX version unavailable");
        nexFiles(job, dir, archive, instance.getLocation(), instance.getDownloadUrl());
        writeInventory(dir);
    }

    static void nexFiles(PackJobs.Job job, Path dir, Path archive, String manifest, String url) throws Exception {
        download(job, url, archive, "", "");
        try (var zip = new ZipFile(archive.toFile())) { extract(job, zip, dir, ""); }
        download(job, manifest, dir.resolve("zyneonInstance.json"), "", "");
        var local = new Zynstance(dir.resolve("zyneonInstance.json").toFile());
        if (local.getMinecraftVersion() == null || local.getId() == null) throw new IOException("Invalid NEX instance manifest");
    }

    public static boolean canUpdate(LocalInstance local) {
        try {
            return "https".equals(URI.create(local.getInstance().getLocation()).getScheme());
        } catch (RuntimeException e) { return false; }
    }

    public static boolean update(LocalInstance local) throws Exception {
        if (!canUpdate(local)) return false;
        Path target = Path.of(local.getPath()).toRealPath();
        String location = local.getInstance().getLocation();
        var job = new PackJobs.Job("nex",local.getInstance().getId(),"",local.getInstance().getName(),target.getParent());
        Path workspace = Files.createDirectories(target.getParent().resolve(".nex-install"));
        if (Files.isSymbolicLink(workspace)) throw new IOException("Invalid installation folder");
        Path temp = Files.createTempDirectory(workspace,"update-");
        boolean retainBackup = false;
        try {
            Path next = Files.createDirectory(temp.resolve("next"));
            Path manifest = next.resolve("zyneonInstance.json");
            download(job,location,manifest,"","");
            var remote = new Zynstance(manifest.toFile());
            if (!Objects.equals(local.getInstance().getId(),remote.getId()) || remote.getMinecraftVersion() == null) throw new IOException("Invalid update manifest");
            if (Objects.equals(remote.getVersion(),local.getInstance().getVersion())) return false;
            Path archive = temp.resolve("pack.zip");
            download(job,remote.getDownloadUrl(),archive,"","");
            try (var zip = new ZipFile(archive.toFile())) { extract(job,zip,next,""); }
            writeInventory(next);
            applyUpdate(target,next,temp.resolve("previous"));
            return true;
        } catch (IOException e) {
            retainBackup = e.getSuppressed().length != 0;
            throw e;
        } finally { if (!retainBackup) cleanScratch(temp); }
    }

    private static final String INVENTORY = ".nex-pack-files.json";

    private static void writeInventory(Path folder) throws IOException {
        try (var files = Files.walk(folder)) {
            var names = files.filter(Files::isRegularFile).map(folder::relativize).map(Path::toString).toList();
            Files.writeString(folder.resolve(INVENTORY),JSON.toJson(names));
        }
    }

    private static void applyUpdate(Path target, Path next, Path backup) throws IOException {
        var affected = new LinkedHashSet<Path>();
        if (Files.isRegularFile(target.resolve(INVENTORY))) {
            var list = JsonParser.parseString(Files.readString(target.resolve(INVENTORY))).getAsJsonArray();
            for (var entry : list) {
                Path file = relative(target,entry.getAsString());
                if (file.startsWith(target.resolve("mods"))) affected.add(target.relativize(file));
            }
        }
        try (var files = Files.walk(next)) {
            files.filter(Files::isRegularFile).map(next::relativize).filter(path -> !path.startsWith("saves")
                    || !Files.exists(target.resolve(path))).forEach(affected::add);
        }
        var moved = new ArrayList<Path>();
        var replaced = new ArrayList<Path>();
        try {
            for (Path path : affected) {
                Path dest = target.resolve(path);
                for (Path parent=dest; !target.equals(parent); parent=parent.getParent()) {
                    if (Files.isSymbolicLink(parent)) throw new IOException("Linked update target: "+path);
                }
                if (Files.exists(dest)) {
                    if (!Files.isRegularFile(dest)) throw new IOException("Invalid update target: "+path);
                    Files.createDirectories(backup.resolve(path).getParent());
                    InstanceFiles.move(dest,backup.resolve(path)); moved.add(path);
                }
                if (Files.exists(next.resolve(path))) {
                    Files.createDirectories(dest.getParent());
                    InstanceFiles.move(next.resolve(path),dest); replaced.add(path);
                }
            }
        } catch (IOException e) {
            for (var p : replaced.reversed()) {
                try { Files.deleteIfExists(target.resolve(p)); }
                catch (IOException restoreError) { e.addSuppressed(restoreError); }
            }
            for (var p : moved.reversed()) {
                try { InstanceFiles.move(backup.resolve(p),target.resolve(p)); }
                catch (IOException restoreError) { e.addSuppressed(restoreError); }
            }
            if (e.getSuppressed().length != 0) NEXApplication.getLogger().err("Update recovery files: " + backup);
            throw e;
        }
    }

    private static void installModrinth(PackJobs.Job job, Path dir, Path archive) throws Exception {
        String id = project(job.project);
        var pack = modrinth("project/"+id).getAsJsonObject();
        var version = modrinth("version/"+project(job.version)).getAsJsonObject();
        if (!value(pack,"id").equals(value(version,"project_id")) || !"modpack".equals(value(pack,"project_type"))) throw new IOException("Invalid Modrinth pack version");
        var files = version.getAsJsonArray("files").asList().stream().map(JsonElement::getAsJsonObject)
                .filter(f -> value(f,"filename").endsWith(".mrpack")).toList();
        var file = files.stream().filter(f -> f.has("primary") && f.get("primary").getAsBoolean()).findFirst()
                .orElseGet(() -> files.stream().findFirst().orElseThrow(() -> new IllegalArgumentException("No client modpack file")));
        modrinthFile(job, List.of(value(file,"url")), archive, file.getAsJsonObject("hashes"));
        try (var zip = new ZipFile(archive.toFile())) {
            var index = read(zip, "modrinth.index.json");
            if (!"minecraft".equals(value(index,"game")) || index.get("formatVersion").getAsInt() != 1) throw new IOException("Unsupported Modrinth pack format");
            var list = index.getAsJsonArray("files");
            job.total = list.size();
            Map<String,String> versionsByPath = new LinkedHashMap<>();
            for (var element : list) {
                job.check();
                var f = element.getAsJsonObject();
                if (!"unsupported".equals(value(child(f,"env"),"client"))) {
                    String path = value(f,"path");
                    Path target = relative(dir,path);
                    if (reserved(dir,target)) throw new IOException("Reserved launcher file");
                    var urls = f.getAsJsonArray("downloads").asList().stream().map(JsonElement::getAsString).toList();
                    modrinthFile(job, urls, target, f.getAsJsonObject("hashes"));
                    for (String url : urls) {
                        var match = MODRINTH_VERSION.matcher(url);
                        if (match.matches()) { versionsByPath.put(path,match.group(1)); break; }
                    }
                }
                job.done++;
            }
            extract(job, zip, dir, "overrides/");
            extract(job, zip, dir, "client-overrides/");
            var builder = builder(job,dir,value(pack,"title"),value(pack,"description"),value(pack,"body"),value(pack,"icon_url"),value(index,"versionId"));
            var deps = index.getAsJsonObject("dependencies");
            String mc = value(deps,"minecraft");
            builder.setMinecraftVersion(mc);
            for (var d : deps.entrySet()) {
                if (!d.getKey().equals("minecraft")) loader(builder, d.getKey().replace("-loader",""), d.getValue().getAsString(), mc);
            }
            var tags = new ArrayList<String>(List.of("modrinth"));
            if (pack.has("categories")) pack.getAsJsonArray("categories").forEach(t -> tags.add(t.getAsString()));
            try {
                var authors = new ArrayList<String>();
                for (var member : modrinth("project/"+id+"/members").getAsJsonArray())
                    authors.add(value(child(member.getAsJsonObject(),"user"),"username"));
                builder.setAuthors(authors);
                writeModrinthContents(dir,versionsByPath);
            } catch (IOException | JsonParseException supplemental) {
                NEXApplication.getLogger().deb("Optional Modrinth author or content metadata unavailable");
            }
            builder.setTags(tags);
            builder.createFile();
        }
    }

    private static final java.util.regex.Pattern MODRINTH_VERSION = java.util.regex.Pattern.compile(
            "https://cdn\\.modrinth\\.com/data/[A-Za-z0-9]+/versions/([A-Za-z0-9]+)/.*");

    private static Map<String,JsonObject> modrinthBatch(String endpoint, Collection<String> ids) throws IOException {
        var unique = ids.stream().distinct().toList();
        var result = new HashMap<String,JsonObject>();
        for (int i=0; i<unique.size(); i+=50) {
            var batch = unique.subList(i,Math.min(i+50,unique.size()));
            for (var item : modrinth(endpoint+"?ids="+enc(JSON.toJson(batch))).getAsJsonArray()) {
                var obj = item.getAsJsonObject();
                result.put(value(obj,"id"),obj);
            }
        }
        return result;
    }

    private static void writeModrinthContents(Path dir, Map<String,String> versionsByPath) throws IOException {
        var versions = modrinthBatch("versions",versionsByPath.values());
        var projects = modrinthBatch("projects",versions.values().stream().map(v -> value(v,"project_id")).toList());
        var contents = new JsonArray();
        for (var entry : versionsByPath.entrySet()) {
            var version = versions.get(entry.getValue());
            var project = projects.get(value(version,"project_id"));
            if (project == null) continue;
            var content = new JsonObject();
            String slug = value(project,"slug");
            content.addProperty("path",entry.getKey());
            content.addProperty("name",value(project,"title"));
            content.addProperty("source","Modrinth");
            content.addProperty("version",value(version,"version_number"));
            content.addProperty("id_or_slug",slug);
            content.addProperty("link","https://modrinth.com/"+value(project,"project_type")+"/"+enc(slug));
            contents.add(content);
        }
        var meta = new JsonObject(); meta.add("contents",contents);
        Files.writeString(dir.resolve("zyneonContents.json"),meta.toString());
    }

    private static void installCurseForge(PackJobs.Job job, Path dir, Path archive) throws Exception {
        int id = Integer.parseInt(job.project), version = Integer.parseInt(job.version);
        var pack = cf("mods/"+id,null).getAsJsonObject("data");
        var file = cf("mods/"+id+"/files/"+version,null).getAsJsonObject("data");
        if (pack.get("classId").getAsInt() != 4471 || file.get("modId").getAsInt() != id) throw new IOException("Invalid CurseForge pack");
        cfFile(job, pack, file, archive);
        try (var zip = new ZipFile(archive.toFile())) {
            var index = read(zip,"manifest.json");
            if (!"minecraftModpack".equals(value(index,"manifestType"))) throw new IOException("Unsupported CurseForge pack format");
            var deps = index.getAsJsonObject("minecraft");
            String mc = value(deps,"version");
            var builder = builder(job,dir,value(pack,"name"),value(pack,"summary"),value(pack,"summary"),value(child(pack,"logo"),"url"),value(file,"displayName"));
            builder.setMinecraftVersion(mc);
            if (deps.has("modLoaders")) {
                var loaders = deps.getAsJsonArray("modLoaders").asList().stream().map(JsonElement::getAsJsonObject).toList();
                var primary = loaders.stream().filter(l -> l.has("primary") && l.get("primary").getAsBoolean()).findFirst().orElse(loaders.isEmpty() ? null : loaders.getFirst());
                if (primary != null) {
                    String[] parts = value(primary,"id").split("-",2);
                    if (parts.length != 2) throw new IOException("Invalid modloader version");
                    loader(builder,parts[0],parts[1],mc);
                }
            }
            var authors = new ArrayList<String>();
            pack.getAsJsonArray("authors").forEach(a -> authors.add(value(a.getAsJsonObject(),"name")));
            builder.setAuthors(authors);
            var tags = new ArrayList<String>(List.of("curseforge"));
            pack.getAsJsonArray("categories").forEach(c -> tags.add(value(c.getAsJsonObject(),"name")));
            builder.setTags(tags);
            installDependencies(job,dir,index.getAsJsonArray("files"));
            String overrides = value(index,"overrides");
            if (!overrides.isBlank()) extract(job,zip,dir,overrides.replaceAll("/+$","") + "/");
            builder.createFile();
        }
    }

    private static void installDependencies(PackJobs.Job job, Path dir, JsonArray list) throws Exception {
        var required = list.asList().stream().map(JsonElement::getAsJsonObject)
                .filter(f -> !f.has("required") || f.get("required").getAsBoolean()).toList();
        job.total = required.size();
        var contents = new JsonArray();
        for (int from = 0; from < required.size(); from += 50) {
            job.check();
            var chunk = required.subList(from, Math.min(from + 50, required.size()));
            var files = batch("mods/files","fileIds",chunk,"fileID");
            var projects = batch("mods","modIds",chunk,"projectID");
            for (var entry : chunk) {
                String id = value(entry,"fileID");
                var f = files.get(id);
                var p = projects.get(value(entry,"projectID"));
                if (f == null || p == null || !value(f,"modId").equals(value(entry,"projectID"))) throw new IOException("CurseForge file unavailable: " + id);
                String folder = switch (p.get("classId").getAsInt()) {
                    case 12 -> "resourcepacks"; case 6552 -> "shaderpacks"; case 17 -> "saves"; default -> "mods";
                };
                String filename = value(f,"fileName");
                if (filename.contains("/") || filename.contains("\\")) throw new IOException("Invalid dependency filename");
                String path = folder + "/" + filename;
                cfFile(job,p,f,relative(dir,path));
                var meta = new JsonObject();
                meta.addProperty("path",path); meta.addProperty("name",value(p,"name")); meta.addProperty("version",value(f,"displayName"));
                meta.addProperty("id_or_slug",value(p,"slug")); meta.addProperty("link",value(child(p,"links"),"websiteUrl"));
                contents.add(meta);
                job.done++;
            }
        }
        var meta = new JsonObject(); meta.add("contents",contents);
        Files.writeString(dir.resolve("zyneonContents.json"),meta.toString());
    }

    private static Map<String,JsonObject> batch(String path, String key, List<JsonObject> rows, String idKey) throws IOException {
        var payload = new JsonObject();
        payload.add(key, JSON.toJsonTree(rows.stream().map(o -> o.get(idKey).getAsInt()).distinct().toList()));
        var map = new HashMap<String,JsonObject>();
        for (var row : cf(path,payload).getAsJsonArray("data")) map.put(value(row.getAsJsonObject(),"id"),row.getAsJsonObject());
        return map;
    }

    private static ZynstanceBuilder builder(PackJobs.Job job, Path dir, String title, String summary, String about, String image, String version) {
        var b = new ZynstanceBuilder(dir.resolve("zyneonInstance.json").toFile());
        b.setName(title); b.setId(job.source+"-"+job.project); b.setVersion(version); b.setSummary(summary); b.setDescription(about);
        if (!image.isBlank()) b.setIconUrl(image);
        b.setOriginUrl("local"); b.setDownloadUrl(job.source);
        return b;
    }

    private static void loader(ZynstanceBuilder b, String type, String ver, String mc) throws IOException {
        b.setMetaProperty("modloader",type);
        switch (type) {
            case "fabric" -> b.setFabricVersion(ver);
            case "forge" -> { b.setForgeVersion(ver); b.setForgeType(Objects.toString(MinecraftVersionUtils.getForgeType(mc),"NEW")); }
            case "neoforge" -> b.setNeoForgeVersion(ver);
            case "quilt" -> b.setQuiltVersion(ver);
            default -> throw new IOException("Unsupported modloader: " + type);
        }
    }

    private static void cfFile(PackJobs.Job job, JsonObject project, JsonObject file, Path target) throws Exception {
        String url = value(file,"downloadUrl");
        String id = value(file,"id"), mod = value(file,"modId");
        String hash = "", algorithm = "";
        if (file.has("hashes")) {
            for (var element : file.getAsJsonArray("hashes")) {
                var h = element.getAsJsonObject();
                if (value(h,"algo").equals("1")) { hash = value(h,"value"); algorithm = "SHA-1"; break; }
                if (value(h,"algo").equals("2")) { hash = value(h,"value"); algorithm = "MD5"; }
            }
        }
        if (url.isBlank()) {
            try { url = value(cf("mods/"+Integer.parseInt(mod)+"/files/"+Integer.parseInt(id)+"/download-url",null),"data"); }
            catch (IOException e) { if (!"CurseForge HTTP 403".equals(e.getMessage())) throw e; }
        }
        if (!url.isBlank()) { download(job,url,target,algorithm,hash); return; }
        String site = value(child(project,"links"),"websiteUrl");
        if (hash.isBlank() || !site.startsWith("https://www.curseforge.com/"))
            throw new IOException("CurseForge download unavailable: "+value(file,"fileName"));
        job.awaitFile(target,value(file,"fileName"),site+"/files/"+Integer.parseInt(id),algorithm,hash);
    }

    static void modrinthFile(PackJobs.Job job, List<String> urls, Path path, JsonObject hashes) throws Exception {
        String sha512 = value(hashes,"sha512"), sha1 = value(hashes,"sha1");
        if (sha512.isBlank() && sha1.isBlank()) throw new IOException("Missing Modrinth file hash");
        IOException failure = new IOException("No download mirror for "+path.getFileName());
        for (String url : urls) {
            job.check();
            try { download(job,url,path,sha512.isBlank() ? "SHA-1" : "SHA-512",sha512.isBlank() ? sha1 : sha512); return; }
            catch (IOException e) { failure = e; }
        }
        throw failure;
    }

    static void download(PackJobs.Job job, String url, Path dest, String algorithm, String expected) throws Exception {
        job.check();
        URI uri = URI.create(url);
        if (!"https".equalsIgnoreCase(uri.getScheme())) throw new IOException("Invalid download URL");
        var c = (HttpURLConnection)uri.toURL().openConnection();
        c.setRequestProperty("User-Agent","ZyneonStudios/NEX-App");
        c.setConnectTimeout(10000); c.setReadTimeout(30000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("Download HTTP "+c.getResponseCode()+" ("+dest.getFileName()+")");
            Files.createDirectories(dest.getParent());
            MessageDigest digest = algorithm.isEmpty() ? null : MessageDigest.getInstance(algorithm);
            long count = 0;
            try (var in = c.getInputStream(); var out = Files.newOutputStream(dest)) {
                byte[] buf = new byte[65536];
                for (int n; (n=in.read(buf)) >= 0;) {
                    job.check(); out.write(buf,0,n); count += n; job.bytes += n;
                    if (digest != null) digest.update(buf,0,n);
                }
            }
            if (c.getContentLengthLong() >= 0 && c.getContentLengthLong() != count) throw new IOException("Incomplete download: "+dest.getFileName());
            if (digest != null && !HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(expected)) throw new IOException("Checksum mismatch: "+dest.getFileName());
        } finally { c.disconnect(); }
    }

    static JsonObject read(ZipFile zip, String name) throws IOException {
        var entry = zip.getEntry(name);
        if (entry == null) throw new IOException("Missing "+name);
        try (var r = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) { return JsonParser.parseReader(r).getAsJsonObject(); }
    }

    static Path relative(Path root, String path) throws IOException {
        String normalized = path.replace('\\','/');
        Path target = root.resolve(normalized).normalize();
        if (normalized.isBlank() || normalized.contains(":") || normalized.startsWith("/") || Arrays.asList(normalized.split("/")).contains("..")
                || !target.startsWith(root) || target.equals(root)) throw new IOException("Invalid pack path");
        return target;
    }

    private static boolean reserved(Path dir,Path file) {
        return Set.of("zyneoninstance.json","zyneonsettings.json",".nex-install",".nex-pack-files.json")
                .contains(dir.relativize(file).getName(0).toString().toLowerCase(Locale.ROOT));
    }

    static void extract(PackJobs.Job job, ZipFile zip, Path dir, String prefix) throws IOException {
        var entries = zip.entries();
        while (entries.hasMoreElements()) {
            job.check();
            var e = entries.nextElement();
            String path = e.getName().replace('\\','/');
            if (e.isDirectory() || !path.startsWith(prefix)) continue;
            Path file = relative(dir,path.substring(prefix.length()));
            if (reserved(dir,file)) continue;
            Files.createDirectories(file.getParent());
            try (var stream = zip.getInputStream(e)) { Files.copy(stream,file,StandardCopyOption.REPLACE_EXISTING); }
        }
    }
}
