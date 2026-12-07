package com.zyneonstudios.apex.nexapp.listeners;

import com.google.gson.Gson;
import com.zyneonstudios.apex.nexapp.launchprocess.MinecraftLauncher;
import com.zyneonstudios.apex.nexapp.launchprocess.MinecraftLauncherHook;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.search.zyndex.ZyndexIntegration;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import com.zyneonstudios.apex.nexapp.utilities.MicrosoftAuthenticator;
import com.zyneonstudios.nexus.instance.ReadableZynstance;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class MinecraftLibrary {
    private static final Gson JSON = new Gson();
    private static final Set<String> starting = ConcurrentHashMap.newKeySet();

    private record Entry(String path, String name, String version, String loader, String summary,
                         String icon, String thumbnail, List<String> tags, String state) {}

    static void list() {
        var manager = NEXApplication.getInstance().getInstanceManager();
        manager.reload();
        List<Entry> entries = new ArrayList<>();
        for (LocalInstance local : manager.getInstances().values()) {
            var instance = local.getInstance();
            if (instance.getMinecraftVersion() == null || instance.getMinecraftVersion().isBlank()) continue;
            entries.add(new Entry(local.getPath(), instance.getName(), instance.getMinecraftVersion(),
                    instance.getModloader(), instance.getSummary(), instance.getIconUrl(),
                    instance.getThumbnailUrl(), instance.getTags(), state(local.getPath())));
        }
        NEXApplication.getInstance().getApplicationFrame().executeJavaScript("window.renderMinecraftLibrary?.("
                + JSON.toJson(entries) + "," + MicrosoftAuthenticator.isLoggedIn() + "," + JSON.toJson(MicrosoftAuthenticator.getUsername()) + ");");
    }

    public static String state(String path) {
        if (starting.contains(path)) return "starting";
        return NEXApplication.getInstance().getInstanceManager().hasRunningInstance(path) ? "running" : "ready";
    }

    public static void notifyState(String path, String state) {
        NEXApplication.getInstance().getApplicationFrame().executeJavaScript("window.minecraftLaunchState?.("
                + JSON.toJson(path) + "," + JSON.toJson(state) + ");");
    }

    public static void start(String identifier) {
        var app = NEXApplication.getInstance();
        LocalInstance local = app.getInstanceManager().getInstance(identifier);
        if (local == null) {
            notifyState(identifier, "missing");
            return;
        }
        String path = local.getPath();
        if (!MicrosoftAuthenticator.isLoggedIn()) {
            notifyState(path, "login");
            return;
        }
        synchronized (app.getInstanceManager()) {
            if (!app.getInstanceManager().getInstances().containsKey(path) || !starting.add(path)) return;
        }
        boolean launched = false;
        try {
            notifyState(path, "starting");
            // JavaUtilities selects the runtime process-wide. Only prepare one launch at a time.
            synchronized (MinecraftLibrary.class) {
                if (!app.getInstanceManager().hasRunningInstance(path)) ZyndexIntegration.update(local);
                synchronized (app.getInstanceManager()) {
                    local = new LocalInstance(new File(path, "zyneonInstance.json").getAbsolutePath());
                }
                launched = launch(app, local);
            }
        } catch (Exception e) {
            NEXApplication.getLogger().err("Minecraft launch failed for " + path + ": " + e.getMessage());
        } finally {
            starting.remove(path);
            notifyState(path, launched || app.getInstanceManager().hasRunningInstance(path) ? state(path) : "failed");
        }
    }

    private static boolean launch(NEXApplication app, LocalInstance local) {
        var instance = local.getInstance();
        var launcher = launcherFor(app, local.getPath(), instance);
        var gameArgs = new ArrayList<>(local.getEnvArgs());
        if (local.isFullscreen()) gameArgs.add("--fullscreen");
        gameArgs.addAll(List.of("--width", String.valueOf(local.getWidth()), "--height", String.valueOf(local.getHeight())));
        launcher.withMinecraftVersion(instance.getMinecraftVersion());
        launcher.withArgs(local.getJvmArgs().toArray(String[]::new));
        launcher.withEnvArgs(gameArgs.toArray(String[]::new));
        launcher.withMinMemory(local.getMemory());
        launcher.withMaxMemory(local.getMemory());
        launcher.withPreLaunchHook(MinecraftLauncherHook.getInstancePreLaunchHook(launcher, local));
        launcher.withPostLaunchHook(MinecraftLauncherHook.getInstancePostLaunchHook(launcher, local));
        launcher.withPostCloseHook(MinecraftLauncherHook.getInstanceGameCloseHook(launcher, local));
        return launcher.launch();
    }

    private static MinecraftLauncher launcherFor(NEXApplication app, String path, ReadableZynstance instance) {
        if (instance.getQuiltVersion() != null)
            return app.getQuiltLauncher(path).withModloaderVersion(instance.getQuiltVersion());
        if (instance.getFabricVersion() != null)
            return app.getFabricLauncher(path).withModloaderVersion(instance.getFabricVersion());
        if (instance.getNeoForgeVersion() != null)
            return app.getNeoForgeLauncher(path).withModloaderVersion(instance.getNeoForgeVersion());
        if (instance.getForgeVersion() != null)
            return app.getForgeLauncher(path).withModloaderVersion(instance.getForgeVersion());
        return app.getVanillaLauncher(path);
    }
}
