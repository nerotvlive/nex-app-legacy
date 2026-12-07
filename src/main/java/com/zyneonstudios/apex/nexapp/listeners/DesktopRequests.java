package com.zyneonstudios.apex.nexapp.listeners;

import com.google.gson.*;
import com.zyneonstudios.apex.nexapp.frame.WebviewAppFrame;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.search.*;
import com.zyneonstudios.apex.nexapp.utilities.*;
import jnafilechooser.api.JnaFileChooser;

import java.awt.Desktop;
import java.awt.KeyboardFocusManager;
import java.nio.file.*;
import java.util.*;

import static com.zyneonstudios.apex.nexapp.search.PackCatalog.value;

final class DesktopRequests {
    private static final Gson JSON = new Gson();

    static void handle(NEXApplication app, String json) {
        var request = JsonParser.parseString(json).getAsJsonObject();
        String id = value(request,"id"), action = value(request,"action");
        if (!id.matches("[a-zA-Z0-9-]{1,80}")) return;
        Object result = null;
        String error = null;
        try {
            result = execute(app,action,request.getAsJsonObject("data"));
        } catch (Exception e) {
            error = Objects.toString(e.getMessage(), e.getClass().getSimpleName());
        }
        app.getApplicationFrame().executeJavaScript("window.resolveDesktopRequest?.("+JSON.toJson(id)+","+JSON.toJson(result)+","+JSON.toJson(error)+");");
    }

    static Object execute(NEXApplication app, String action, JsonObject data) throws Exception {
        var settings = app.getLocalSettings();
        String source = value(data,"source");
        if (action.startsWith("instance.")) return InstanceOptions.perform(app,action,data);
        if (action.startsWith("accounts.")) {
            synchronized (MicrosoftAuthenticator.class) {
                String uuid = value(data,"uuid");
                switch (action) {
                    case "accounts.add" -> { if (!MicrosoftAuthenticator.startLogin(true)) throw new IllegalStateException("Microsoft sign-in did not finish"); }
                    case "accounts.select" -> { if (!MicrosoftAuthenticator.select(uuid)) throw new IllegalStateException("Microsoft sign-in expired or unavailable"); }
                    case "accounts.remove" -> {
                        if (MicrosoftAuthenticator.accounts().stream().noneMatch(a -> a.uuid().equals(uuid))) throw new IllegalArgumentException("Account not found");
                        MicrosoftAuthenticator.logout(uuid);
                    }
                    case "accounts.list" -> {}
                    default -> throw new IllegalArgumentException("Unknown account action");
                }
                return MicrosoftAuthenticator.accounts();
            }
        }
        return switch (action) {
            case "catalog.sources" -> Map.of("modrinth",settings.isDiscoverSearchModrinth(),"curseforge",settings.isDiscoverSearchCurseForge(),"nex",settings.isDiscoverSearchNEX());
            case "catalog.source" -> {
                boolean enabled = data.get("enabled").getAsBoolean();
                synchronized (app.getSettings()) {
                    switch (source) {
                        case "nex" -> settings.setDiscoverSearchNEX(enabled);
                        case "modrinth" -> settings.setDiscoverSearchModrinth(enabled);
                        case "curseforge" -> settings.setDiscoverSearchCurseForge(enabled);
                        default -> throw new IllegalArgumentException("Unknown source");
                    }
                }
                yield true;
            }
            case "catalog.search" -> PackCatalog.search(data);
            case "catalog.filters" -> PackCatalog.filters(source,value(data,"field"));
            case "catalog.releases" -> PackCatalog.releases(data);
            case "catalog.install" -> PackJobs.start(source,value(data,"project"),value(data,"version"),value(data,"name"),Path.of(settings.getDefaultMinecraftPath()));
            case "downloads.list" -> Map.of("packs",PackJobs.list(),"files",app.getDownloadManager().getDownloads().values().stream().map(d ->
                    new FileTransfer(d.getId(),d.getName(),d.getState().name(),d.getPath().toString(),d.getUrl().toString(),d.getLastBytesRead(),d.getFileSize(),d.getPercent(),
                            d.getStartTime() == null ? 0 : d.getElapsedTime().getSeconds(), d.getStartTime() == null ? 0 : d.getSpeedMbps())).toList());
            case "downloads.retry" -> PackJobs.retry(value(data,"id"));
            case "downloads.file" -> {
                var chooser = new JnaFileChooser();
                chooser.setMode(JnaFileChooser.Mode.Files);
                if (chooser.showOpenDialog(KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow()))
                    PackJobs.supply(value(data,"id"),chooser.getSelectedFile().toPath());
                yield true;
            }
            case "downloads.control" -> {
                String id = value(data,"id"), control = value(data,"control");
                if (!PackJobs.control(id,control)) {
                    var d = app.getDownloadManager().getDownloads().get(UUID.fromString(id));
                    if (d == null) throw new IllegalArgumentException("Unknown download");
                    switch (control) {
                        case "pause" -> d.pause(); case "resume" -> d.queueResume(); case "cancel" -> d.cancel();
                        default -> throw new IllegalArgumentException("Unknown download action");
                    }
                }
                yield true;
            }
            case "app.version" -> app.getVersionInfo();
            case "app.preferences" -> Map.of("discord",!app.getSettings().has("settings.discord.rpc") || app.getSettings().getBool("settings.discord.rpc"),
                    "version",app.getVersion(),"mergeNavigation",settings.mergeNavigation(),"killOnExit",settings.useKillOnExit(),"fallback",settings.useFallbackWindow(),
                    "supportsIntegratedTitlebar",app.getApplicationFrame() instanceof WebviewAppFrame && WebviewAppFrame.supportsIntegratedTitlebar());
            case "app.preference" -> {
                boolean enabled = data.get("enabled").getAsBoolean();
                switch (value(data,"key")) {
                    case "discord" -> {
                        if (enabled) DiscordRichPresence.startRPC(); else DiscordRichPresence.stopRPC();
                        app.getSettings().set("settings.discord.rpc",enabled);
                    }
                    case "mergeNavigation" -> settings.setMergeNavigation(enabled);
                    case "killOnExit" -> settings.setKillOnExit(enabled);
                    case "fallback" -> settings.setUseFallbackWindow(enabled);
                    default -> throw new IllegalArgumentException("Unknown preference");
                }
                yield true;
            }
            case "app.exit" -> { NEXApplication.stop(0); yield true; }
            case "app.restart" -> { NEXApplication.restart(); yield true; }
            case "app.openUrl" -> {
                var uri = java.net.URI.create(value(data,"url"));
                if (!Set.of("https","http").contains(uri.getScheme()) || uri.getHost()==null) throw new IllegalArgumentException("Invalid web address");
                Desktop.getDesktop().browse(uri);
                yield true;
            }
            case "folder.choose" -> {
                var fc = new JnaFileChooser();
                fc.setMode(JnaFileChooser.Mode.Directories);
                yield fc.showOpenDialog(KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow()) ? fc.getSelectedFile().getAbsolutePath() : null;
            }
            case "runtime.info", "runtime.install", "folder.open" -> runtime(app,action,value(data,"field"));
            default -> throw new IllegalArgumentException("Unknown desktop request");
        };
    }

    private record FileTransfer(String id,String name,String state,String path,String url,long bytes,long size,double percent,long seconds,double speed) {}

    private static Object runtime(NEXApplication app,String action,String field) throws Exception {
        var d = MinecraftSettings.defaults(app);
        String current = switch (field) {
            case "java8" -> d.java8(); case "java17" -> d.java17(); case "java21" -> d.java21();
            case "java25" -> d.java25(); case "path" -> d.path(); default -> throw new IllegalArgumentException("Unknown folder");
        };
        Path managed = Path.of(app.getWorkingPath()).resolve(field.equals("path") ? "instances" : "libs/java-"+field.substring(4)).toAbsolutePath();
        if (action.equals("runtime.info")) {
            boolean exists = field.equals("path") ? Files.isDirectory(Path.of(current)) :
                    Files.isRegularFile(Path.of(current,"bin",java.io.File.separatorChar == '\\' ? "java.exe" : "java"));
            return Map.of("managed",managed.toString(),"exists",exists);
        }
        if (action.equals("folder.open")) { Desktop.getDesktop().open(Path.of(current).toFile()); return true; }
        if (field.equals("path")) throw new IllegalArgumentException("Select a Java runtime");
        synchronized (JavaUtilities.class) {
            if (Files.notExists(managed) && !JavaUtilities.installJava(field.substring(4),managed.toString())) throw new IllegalStateException("Java download failed");
            if (!Files.isRegularFile(managed.resolve("bin").resolve(java.io.File.separatorChar == '\\' ? "java.exe" : "java"))) throw new IllegalStateException("Incomplete runtime directory");
            return managed.toString();
        }
    }
}
