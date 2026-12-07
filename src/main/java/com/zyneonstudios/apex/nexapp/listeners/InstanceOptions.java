package com.zyneonstudios.apex.nexapp.listeners;

import com.google.gson.*;
import com.zyneonstudios.apex.nexapp.launchprocess.MinecraftVersionUtils;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import com.zyneonstudios.nexus.utilities.storage.JsonStorage;
import com.zyneonstudios.apex.nexapp.search.PackInstaller;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.InstanceFiles;
import net.querz.nbt.io.NBTUtil;
import net.querz.nbt.tag.CompoundTag;

import java.awt.Desktop;
import java.nio.file.*;
import java.util.*;

final class InstanceOptions {
    private static final List<String> LISTS = List.of("jvmArgs", "envArgs", "preLaunchCommands", "onLaunchCommands", "onExitCommands");
    private static final List<String> LOADERS = List.of("fabric", "forge", "neoforge", "quilt");
    private static final Gson JSON = new Gson();

    static Object perform(NEXApplication app, String action, JsonObject request) throws Exception {
        var manager = app.getInstanceManager();
        synchronized (manager) {
            var local = manager.getInstances().get(request.get("path").getAsString());
            if (local == null) throw new IllegalArgumentException("Instance not found");
            Path dir = Path.of(local.getPath()).toRealPath();
            Path root = Path.of(app.getLocalSettings().getDefaultMinecraftPath()).toRealPath();
            if (!dir.equals(root.resolve(Path.of(local.getPath()).getFileName()))) {
                throw new IllegalArgumentException("Instance outside the selected folder");
            }
            return switch (action) {
                case "instance.details" -> details(app, local);
                case "instance.folder" -> { Desktop.getDesktop().open(dir.toFile()); yield true; }
                case "instance.save" -> {
                    var overrides = request.getAsJsonObject("overrides");
                    var game = request.getAsJsonObject("game");
                    var settings = overrides(local);
                    for (String key : defaults(app).keySet()) {
                        settings.remove(key);
                        if (overrides.has(key)) settings.add(key, validated(key, overrides.get(key)));
                    }
                    if (game != null) saveGame(local, dir, game);
                    local.getSettings().set("settings", settings);
                    local.reloadSettings();
                    yield true;
                }
                case "instance.update" -> { requireIdle(local); yield PackInstaller.update(local); }
                case "instance.delete" -> {
                    requireIdle(local);
                    InstanceFiles.delete(dir);
                    manager.reload();
                    yield true;
                }
                default -> throw new IllegalArgumentException("Unknown instance action");
            };
        }
    }

    private static JsonObject overrides(LocalInstance local) {
        return local.getSettings().has("settings") ?
                JSON.toJsonTree(local.getSettings().get("settings")).getAsJsonObject() : new JsonObject();
    }

    private static Map<String,Object> defaults(NEXApplication app) {
        var d = MinecraftSettings.defaults(app);
        return Map.of("width", d.width(), "height", d.height(), "memory", d.memory(), "fullscreen", d.fullscreen(),
                "envArgs", d.gameArgs(), "jvmArgs", d.jvmArgs(), "preLaunchCommands", d.preLaunch(),
                "onLaunchCommands", d.onLaunch(), "onExitCommands", d.onExit(), "javaMajor", "auto");
    }

    private static JsonElement validated(String key, JsonElement v) {
        boolean valid;
        if (LISTS.contains(key)) {
            valid = v.isJsonArray() && v.getAsJsonArray().asList().stream().allMatch(e -> e.isJsonPrimitive() && e.getAsJsonPrimitive().isString());
        } else if (key.equals("fullscreen")) {
            valid = v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean();
        } else if (key.equals("javaMajor")) {
            valid = Set.of("8", "17", "21", "25").contains(v.getAsString());
        } else {
            valid = v.getAsBigDecimal().intValueExact() >= (key.equals("memory") ? 512 : 1);
        }
        if (!valid) throw new IllegalArgumentException("Invalid value for " + key);
        return v;
    }

    private static void requireIdle(LocalInstance local) {
        if (!MinecraftLibrary.state(local.getPath()).equals("ready")) throw new IllegalStateException("Instance is in use");
    }

    private static void saveGame(LocalInstance local, Path dir, JsonObject game) {
        requireIdle(local);
        String mc = game.get("minecraft").getAsString(), loader = game.get("loader").getAsString();
        String ver = game.get("loaderVersion").getAsString();
        if (!MinecraftInstanceCreator.validVersion(mc) || (!loader.equals("vanilla") && (!LOADERS.contains(loader) || !MinecraftInstanceCreator.validVersion(ver))))
            throw new IllegalArgumentException("Invalid game or loader version");
        var storage = new JsonStorage(dir.resolve("zyneonInstance.json").toString());
        var instance = JSON.toJsonTree(storage.get("instance")).getAsJsonObject();
        var versions = instance.getAsJsonObject("versions");
        versions.addProperty("minecraft", mc);
        LOADERS.forEach(versions::remove);
        if (!loader.equals("vanilla")) versions.addProperty(loader, ver);
        if (!instance.has("meta")) instance.add("meta", new JsonObject());
        var meta = instance.getAsJsonObject("meta");
        meta.addProperty("modloader", loader);
        if (loader.equals("forge")) meta.addProperty("forgeType", Objects.toString(MinecraftVersionUtils.getForgeType(mc), "NEW"));
        else meta.remove("forgeType");
        storage.set("instance", instance);
    }

    private record Content(String group, String name, String detail) {}
    private record Details(String name, String about, String id, String version, String minecraft, String loader,
                           String loaderVersion, String defaultJava, boolean updatable, Map<String,Object> defaults, JsonObject overrides, List<Content> contents) {}

    private static Details details(NEXApplication app, LocalInstance local) {
        local.reloadSettings();
        local.reloadContents();
        var i = local.getInstance();
        var contents = new ArrayList<Content>();
        var dir = Path.of(local.getPath());
        for (var item : local.getContentsByPathMap().values()) {
            String name = item.name(), group = item.path().split("/", 2)[0];
            if (group.equals("saves")) {
                try {
                    var data = (CompoundTag)NBTUtil.read(dir.resolve(item.path()).resolve("level.dat").toFile()).getTag();
                    String title = data.getCompoundTag("Data").getString("LevelName");
                    if (!title.isBlank()) name = title;
                } catch (Exception ignored) { /* Worlds without metadata use their directory name. */ }
            }
            String detail = item.path();
            if (!group.equals("saves") && !"Not added via Zyneon Desktop".equals(item.version())) {
                String author = "custom source".equals(item.author()) ? "" : item.author() + " · ";
                detail = author + item.version() + " · " + item.path();
            }
            contents.add(new Content(group, name, detail));
        }
        var servers = dir.resolve("servers.dat").toFile();
        if (servers.isFile()) {
            try {
                var tag = (CompoundTag)NBTUtil.read(servers).getTag();
                for (var server : tag.getListTag("servers").asCompoundTagList())
                    contents.add(new Content("servers", server.getString("name"), server.getString("ip")));
            } catch (Exception ignored) { /* Other contents remain readable. */ }
        }
        contents.sort(Comparator.comparing(Content::name, String.CASE_INSENSITIVE_ORDER));
        String[] versions = {i.getFabricVersion(), i.getForgeVersion(), i.getNeoForgeVersion(), i.getQuiltVersion()};
        String loader = "vanilla", version = "";
        for (int n = 0; n < versions.length; n++) if (versions[n] != null) { loader = LOADERS.get(n); version = versions[n]; break; }
        String defaultJava = switch (MinecraftVersionUtils.getType(i.getMinecraftVersion())) {
            case VERY_OLD -> "8"; case OLD -> "17"; case SEMI_NEW -> "21"; case NEW -> "25";
        };
        return new Details(i.getName(), local.getAbout(), i.getId(), i.getVersion(), i.getMinecraftVersion(), loader,
                version, defaultJava, PackInstaller.canUpdate(local), defaults(app), overrides(local), contents);
    }
}
