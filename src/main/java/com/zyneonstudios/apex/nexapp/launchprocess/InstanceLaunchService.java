package com.zyneonstudios.apex.nexapp.launchprocess;

import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.launchprocess.modloaders.ModloaderLauncher;
import com.zyneonstudios.apex.nexapp.launchprocess.vanilla.VanillaLauncher;
import com.zyneonstudios.apex.nexapp.search.zyndex.ZyndexIntegration;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import com.zyneonstudios.apex.nexapp.utilities.MicrosoftAuthenticator;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Serializes preparation because OpenLauncherLib's Java runtime selection is process-wide. */
public final class InstanceLaunchService {
    public record Status(String state, String message) {
        public boolean busy() {
            return state.equals("starting") || state.equals("running");
        }
    }

    private static final Status READY = new Status("ready", "");
    private static final Map<String, Status> states = new ConcurrentHashMap<>();
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("minecraft-launch").factory());

    private InstanceLaunchService() {}

    public static Status status(LocalInstance instance) {
        return states.getOrDefault(instance.getPath(), READY);
    }

    public static synchronized Status start(LocalInstance instance) {
        if (!MicrosoftAuthenticator.isLoggedIn()) {
            throw new IllegalStateException("Sign in with a Microsoft account that owns Minecraft in Settings.");
        }
        if (status(instance).busy()) {
            throw new IllegalStateException("This instance is already starting or running.");
        }
        var starting = new Status("starting", "Preparing Minecraft…");
        states.put(instance.getPath(), starting);
        worker.execute(() -> launch(instance));
        return starting;
    }

    private static void launch(LocalInstance selected) {
        String path = selected.getPath();
        try {
            var app = NEXApplication.getInstance();
            if (ZyndexIntegration.update(selected)) {
                app.getInstanceManager().reload();
            }
            // Read defaults again so changes made after opening the library take effect.
            var local = new LocalInstance(Path.of(path, "zyneonInstance.json").toString());
            var pack = local.getInstance();
            VanillaLauncher launcher;
            String version = null;
            if (pack.getFabricVersion() != null) {
                launcher = app.getFabricLauncher(path);
                version = pack.getFabricVersion();
            } else if (pack.getNeoForgeVersion() != null) {
                launcher = app.getNeoForgeLauncher(path);
                version = pack.getNeoForgeVersion();
            } else if (pack.getForgeVersion() != null) {
                launcher = app.getForgeLauncher(path);
                version = pack.getForgeVersion();
            } else if (pack.getQuiltVersion() != null) {
                launcher = app.getQuiltLauncher(path);
                version = pack.getQuiltVersion();
            } else {
                launcher = app.getVanillaLauncher(path);
            }
            if (launcher == null) throw new IllegalStateException("The selected account has signed out.");
            if (launcher instanceof ModloaderLauncher modded) modded.withModloaderVersion(version);
            configure(launcher, local);
            if (!launcher.launch()) throw new IllegalStateException("Minecraft installation or launch failed. Check the launcher log.");
            Process process = launcher.getGameProcess();
            if (process == null) throw new IllegalStateException("Minecraft exited during startup. Check the instance log.");
            app.getLocalSettings().setLastInstanceId(path);
            app.getInstanceManager().addRunningInstance(process, path);
            states.put(path, new Status("running", "Minecraft is running."));
            process.onExit().thenAccept(exited -> {
                app.getInstanceManager().removeRunningInstance(exited);
                if (exited.exitValue() == 0) states.remove(path);
                else states.put(path, new Status("failed", "Minecraft exited with code " + exited.exitValue() + ". Check the instance log."));
            });
        } catch (Exception e) {
            String message = e.getMessage() == null ? "Minecraft failed to start." : e.getMessage();
            states.put(path, new Status("failed", message));
            NEXApplication.getLogger().err("[Minecraft Launcher] " + message);
        }
    }

    static void configure(VanillaLauncher launcher, LocalInstance local) {
        launcher.withRuntime(local.getJavaVersion(), local.getEnvironment());
        var gameArgs = new ArrayList<>(local.getEnvArgs());
        gameArgs.addAll(List.of("--width", Integer.toString(local.getWidth()), "--height", Integer.toString(local.getHeight())));
        if (local.isFullscreen()) gameArgs.add("--fullscreen");
        launcher.withMinecraftVersion(local.getInstance().getMinecraftVersion())
                .withMinMemory(Math.min(1024, local.getMemory()))
                .withMaxMemory(local.getMemory())
                .withArgs(local.getJvmArgs().toArray(String[]::new))
                .withEnvArgs(gameArgs.toArray(String[]::new))
                .withPreLaunchHook(MinecraftLauncherHook.getInstancePreLaunchHook(launcher, local))
                .withPostLaunchHook(MinecraftLauncherHook.getInstancePostLaunchHook(launcher, local))
                .withPostCloseHook(MinecraftLauncherHook.getInstanceGameCloseHook(launcher, local));
    }

    public static void forget(LocalInstance instance) {
        states.remove(instance.getPath());
    }
}
