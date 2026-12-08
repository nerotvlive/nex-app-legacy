package com.zyneonstudios.apex.nexapp.web;

import com.zyneonstudios.apex.nexapp.main.ApplicationSettings;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.utilities.DiscordRichPresence;
import com.zyneonstudios.apex.nexapp.utilities.JavaUtilities;
import jnafilechooser.api.JnaFileChooser;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Desktop;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;
import javax.swing.JDialog;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {
    private final AtomicBoolean installingJava = new AtomicBoolean();
    private final AtomicBoolean choosingFolder = new AtomicBoolean();
    public record General(Boolean minimizeOnLaunch, Boolean discordPresence, Boolean fallbackWindow,
                          Boolean nex, Boolean curseforge, Boolean modrinth) {}
    public record Game(Boolean fullscreen, Integer width, Integer height, Integer memory,
                       List<String> jvmArgs, List<String> envArgs, Map<String, String> environment, String javaVersion) {}
    public record RuntimeInfo(String version, String path, String installedVersion, boolean managed) {}
    public record Settings(General general, Game game, String instancePath, long maxMemory, List<RuntimeInfo> runtimes, String startPage) {}
    public record StartPage(String page) {}

    @GetMapping("/start-page")
    public synchronized StartPage startPage() {
        var storage = app().getSettings();
        return new StartPage(storage.has("settings.window.startPage") ? storage.getString("settings.window.startPage") : null);
    }

    @PutMapping("/start-page")
    public synchronized StartPage startPage(@RequestBody StartPage selection) {
        if (selection.page == null || !List.of("dashboard", "library", "discover", "settings", "downloads", "search").contains(selection.page)) {
            throw invalid("Unknown start page.");
        }
        app().getSettings().set("settings.window.startPage", selection.page);
        return selection;
    }

    private NEXApplication app() { return NEXApplication.getInstance(); }
    private ApplicationSettings settings() { return app().getLocalSettings(); }

    private long maxMemory() {
        return Math.max(1024, ((com.sun.management.OperatingSystemMXBean) ManagementFactory
                .getOperatingSystemMXBean()).getTotalMemorySize() / (1024 * 1024));
    }

    private boolean discordEnabled() {
        return !app().getSettings().has("settings.discord.rpc") || app().getSettings().getBool("settings.discord.rpc");
    }

    @GetMapping
    public synchronized Settings read() {
        var s = settings();
        return new Settings(
                new General(s.minimizeApp(), discordEnabled(), app().getSettings().getBool("settings.window.useFallback"), s.isDiscoverSearchNEX(),
                        s.isDiscoverSearchCurseForge(), s.isDiscoverSearchModrinth()),
                new Game(s.getDefaultMinecraftFullscreen(), s.getDefaultMinecraftWindowWidth(),
                        s.getDefaultMinecraftWindowHeight(), s.getDefaultMinecraftMemory(),
                        s.getDefaultMinecraftJVMArgs(), s.getDefaultMinecraftEnvArgs(), s.getDefaultMinecraftEnvironment(),
                        s.getDefaultMinecraftJavaVersion()),
                s.getDefaultMinecraftPath(), maxMemory(),
                List.of("25", "21", "17", "8").stream().map(version -> {
                    String target = "java-" + version;
                    Path path = configuredPath(target);
                    return new RuntimeInfo(version, path.toString(), JavaUtilities.getJavaVersion(path.toString()),
                            path.equals(defaultPath(target)));
                }).toList(), startPage().page);
    }

    @PutMapping("/general")
    public synchronized Settings general(@RequestBody General g) {
        if (g.minimizeOnLaunch == null || g.discordPresence == null || g.fallbackWindow == null ||
                g.nex == null || g.curseforge == null || g.modrinth == null) throw invalid("Incomplete general settings.");
        if (!(g.nex || g.curseforge || g.modrinth)) throw invalid("Select at least one combined search provider.");
        var s = settings();
        if (discordEnabled() != g.discordPresence) {
            if (g.discordPresence) DiscordRichPresence.startRPC(); else DiscordRichPresence.stopRPC();
            app().getSettings().set("settings.discord.rpc", g.discordPresence);
        }
        s.setMinimizeApp(g.minimizeOnLaunch);
        // The active frame still needs its original renderer during shutdown.
        app().getSettings().set("settings.window.useFallback", g.fallbackWindow);
        s.setDiscoverSearchNEX(g.nex);
        s.setDiscoverSearchCurseForge(g.curseforge);
        s.setDiscoverSearchModrinth(g.modrinth);
        return read();
    }

    @PutMapping("/game")
    public synchronized Settings game(@RequestBody Game g) {
        if (g.fullscreen == null || g.width == null || g.height == null || g.memory == null ||
                g.width < 1 || g.width > 32768 || g.height < 1 || g.height > 32768 ||
                g.memory < 1024 || g.memory > maxMemory()) throw invalid("Check window dimensions and available memory.");
        InstancesController.validateArgs(g.jvmArgs);
        InstancesController.validateArgs(g.envArgs);
        if (g.javaVersion != null && !List.of("auto", "8", "17", "21", "25").contains(g.javaVersion)) {
            throw invalid("Choose automatic Java selection or a configured Java version.");
        }
        var s = settings();
        if (g.environment != null) {
            InstancesController.validateEnvironment(g.environment);
            s.setDefaultMinecraftEnvironment(g.environment);
        }
        if (g.javaVersion != null) s.setDefaultMinecraftJavaVersion(g.javaVersion);
        s.setDefaultMinecraftJVMArgs(new ArrayList<>(g.jvmArgs));
        s.setDefaultMinecraftEnvArgs(new ArrayList<>(g.envArgs));
        s.setDefaultMinecraftMemory(g.memory);
        s.setDefaultMinecraftFullscreen(g.fullscreen);
        s.setDefaultMinecraftWindowWidth(g.width);
        s.setDefaultMinecraftWindowHeight(g.height);
        return read();
    }

    @PostMapping("/folders/{target}/choose")
    public Settings chooseFolder(@PathVariable String target) throws Exception {
        configuredPath(target);
        if (!choosingFolder.compareAndSet(false, true)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A folder chooser is already open.");
        }
        try {
            File selected = chooseDirectory();
            if (selected != null) {
                if (!selected.isDirectory()) throw invalid("Choose an existing folder.");
                if (target.startsWith("java-") && !target.substring(5).equals(JavaUtilities.getJavaVersion(selected.toString()))) {
                    throw invalid("Choose the Java " + target.substring(5) + " home folder containing bin and release.");
                }
                storePath(target, selected.toPath());
            }
            return read();
        } finally {
            choosingFolder.set(false);
        }
    }

    private File chooseDirectory() throws Exception {
        FutureTask<File> dialog = new FutureTask<>(() -> {
            JnaFileChooser chooser = new JnaFileChooser();
            chooser.setMode(JnaFileChooser.Mode.Directories);
            Window owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
            if (owner != null) return chooser.showOpenDialog(owner) ? chooser.getSelectedFile() : null;
            // A native webview has no AWT window. The Windows picker requires a real owner handle.
            JDialog dialogOwner = new JDialog();
            dialogOwner.setUndecorated(true);
            dialogOwner.setSize(1, 1);
            dialogOwner.setLocationRelativeTo(null);
            dialogOwner.setAlwaysOnTop(true);
            try {
                dialogOwner.setVisible(true);
                return chooser.showOpenDialog(dialogOwner) ? chooser.getSelectedFile() : null;
            } finally {
                dialogOwner.dispose();
            }
        });
        SwingUtilities.invokeLater(dialog);
        return dialog.get();
    }

    @PostMapping("/folders/{target}/reset")
    public synchronized Settings resetFolder(@PathVariable String target) {
        storePath(target, defaultPath(target));
        return read();
    }

    @PostMapping("/folders/{target}/open")
    public void openFolder(@PathVariable String target) throws Exception {
        Path path = configuredPath(target);
        if (!Files.isDirectory(path) && target.equals("instances")) Files.createDirectories(path);
        if (!Files.isDirectory(path)) throw invalid("The selected directory does not exist.");
        Desktop.getDesktop().open(path.toFile());
    }

    @PostMapping("/java/{version}/install")
    public Settings install(@PathVariable String version) {
        String target = "java-" + version;
        Path managed = defaultPath(target);
        if (!managed.equals(configuredPath(target))) throw invalid("Reset the runtime folder to install a managed JDK.");
        if (!installingJava.compareAndSet(false, true)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A Java installation is already in progress.");
        }
        try {
            if (!JavaUtilities.installJava(version, managed.toString())) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The Java runtime could not be installed.");
            }
            return read();
        } finally {
            installingJava.set(false);
        }
    }

    private synchronized Path configuredPath(String target) {
        String path = switch (target) {
            case "instances" -> settings().getDefaultMinecraftPath();
            case "java-25" -> settings().getJava25Path();
            case "java-21" -> settings().getJava21Path();
            case "java-17" -> settings().getJava17Path();
            case "java-8" -> settings().getJava8Path();
            default -> throw invalid("Unknown folder.");
        };
        return Path.of(path).toAbsolutePath().normalize();
    }

    private Path defaultPath(String target) {
        Path working = Path.of(app().getWorkingPath()).toAbsolutePath().normalize();
        return switch (target) {
            case "instances" -> working.resolve("instances");
            case "java-8", "java-17", "java-21", "java-25" -> working.resolve("libs").resolve(target);
            default -> throw invalid("Unknown folder.");
        };
    }

    private synchronized void storePath(String target, Path selected) {
        String path = selected.toAbsolutePath().normalize().toString().replace('\\', '/');
        switch (target) {
            case "instances" -> settings().setDefaultMinecraftPath(path.endsWith("/") ? path : path + "/");
            case "java-25" -> settings().setJre25path(path);
            case "java-21" -> settings().setJre21path(path);
            case "java-17" -> settings().setJre17path(path);
            case "java-8" -> settings().setJre8path(path);
            default -> throw invalid("Unknown folder.");
        }
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
