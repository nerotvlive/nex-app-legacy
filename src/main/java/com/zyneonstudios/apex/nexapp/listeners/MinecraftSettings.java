package com.zyneonstudios.apex.nexapp.listeners;

import com.google.gson.Gson;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

record MinecraftSettings(String path, int memory, int width, int height, boolean fullscreen, boolean minimize,
                         ArrayList<String> jvmArgs, ArrayList<String> gameArgs, ArrayList<String> preLaunch,
                         ArrayList<String> onLaunch, ArrayList<String> onExit,
                         String java8, String java17, String java21, String java25) {
    private static final Gson JSON = new Gson();

    static MinecraftSettings defaults(NEXApplication app) {
        synchronized (app.getSettings()) {
            var settings = app.getLocalSettings();
            return new MinecraftSettings(settings.getDefaultMinecraftPath(), settings.getDefaultMinecraftMemory(),
                    settings.getDefaultMinecraftWindowWidth(), settings.getDefaultMinecraftWindowHeight(),
                    settings.getDefaultMinecraftFullscreen(), settings.minimizeApp(), settings.getDefaultMinecraftJVMArgs(),
                    settings.getDefaultMinecraftEnvArgs(), settings.getDefaultMinecraftPreLaunchCommands(),
                    settings.getDefaultMinecraftOnLaunchCommands(), settings.getDefaultMinecraftOnExitCommands(),
                    settings.getJava8Path(), settings.getJava17Path(), settings.getJava21Path(), settings.getJava25Path());
        }
    }

    static void show(NEXApplication app) {
        app.getApplicationFrame().executeJavaScript("window.renderMinecraftSettings?.(" + JSON.toJson(defaults(app)) + ");");
    }

    static void save(NEXApplication app, String json) {
        var values = JSON.fromJson(json, MinecraftSettings.class);
        String invalidField = values.validate();
        if (invalidField != null) {
            app.getApplicationFrame().executeJavaScript("window.minecraftSettingsSaved?.(" + JSON.toJson(invalidField) + ");");
            return;
        }
        synchronized (app.getSettings()) {
            var settings = app.getLocalSettings();
            settings.setDefaultMinecraftPath(values.path);
            settings.setDefaultMinecraftMemory(values.memory);
            settings.setDefaultMinecraftWindowWidth(values.width);
            settings.setDefaultMinecraftWindowHeight(values.height);
            settings.setDefaultMinecraftFullscreen(values.fullscreen);
            settings.setMinimizeApp(values.minimize);
            settings.setDefaultMinecraftJVMArgs(values.jvmArgs);
            settings.setDefaultMinecraftEnvArgs(values.gameArgs);
            settings.setDefaultMinecraftPreLaunchCommands(values.preLaunch);
            settings.setDefaultMinecraftOnLaunchCommands(values.onLaunch);
            settings.setDefaultMinecraftOnExitCommands(values.onExit);
            settings.setJre8path(values.java8);
            settings.setJre17path(values.java17);
            settings.setJre21path(values.java21);
            settings.setJre25path(values.java25);
        }
        app.getApplicationFrame().executeJavaScript("window.minecraftSettingsSaved?.(null);");
    }

    private String validate() {
        if (path == null || path.isBlank() || !Files.isDirectory(Path.of(path)) || !Files.isReadable(Path.of(path))) return "path";
        if (width < 1) return "width";
        if (height < 1) return "height";
        if (memory < 1024) return "memory";
        if (!validRuntime(java8)) return "java8";
        if (!validRuntime(java17)) return "java17";
        if (!validRuntime(java21)) return "java21";
        if (!validRuntime(java25)) return "java25";
        for (var lines : List.of(jvmArgs, gameArgs, preLaunch, onLaunch, onExit)) {
            if (lines.contains(null)) throw new IllegalArgumentException("Invalid launch argument");
        }
        return null;
    }

    private static boolean validRuntime(String directory) {
        if (directory == null || directory.isBlank()) return false;
        Path home = Path.of(directory);
        // Missing runtimes are provisioned by JavaUtilities on the first launch.
        String executable = java.io.File.separatorChar == '\\' ? "java.exe" : "java";
        return Files.notExists(home) || Files.isRegularFile(home.resolve("bin").resolve(executable));
    }
}
