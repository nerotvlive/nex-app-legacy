package com.zyneonstudios.apex.nexapp.web;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zyneonstudios.apex.nexapp.launchprocess.InstanceLaunchService;
import com.zyneonstudios.apex.nexapp.launchprocess.MinecraftVersionUtils;
import com.zyneonstudios.apex.nexapp.utilities.JavaUtilities;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.search.PackFiles;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.InstanceJsonStorage;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstanceManager;
import com.zyneonstudios.apex.nexapp.utilities.MicrosoftAuthenticator;
import com.zyneonstudios.nexus.instance.ZynstanceBuilder;
import com.zyneonstudios.verget.Verget;
import com.zyneonstudios.verget.minecraft.MinecraftVerget;
import net.querz.nbt.io.NBTUtil;
import net.querz.nbt.tag.CompoundTag;
import org.apache.commons.io.FileUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

import static com.zyneonstudios.apex.nexapp.web.RootController.OBJECT_MAPPER;

@RestController
@RequestMapping("/api")
public class InstancesController {
    private static final Set<String> LOADERS = Set.of("vanilla", "experimental", "fabric", "forge", "neoforge", "quilt");

    private LocalInstanceManager manager() {
        var app = NEXApplication.getInstance();
        if (app == null || app.getInstanceManager() == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The library is still loading.");
        }
        return app.getInstanceManager();
    }

    private LocalInstance instance(String key) {
        LocalInstance local = manager().getInstanceByKey(key);
        if (local == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Instance no longer exists.");
        return local;
    }

    private ObjectNode summary(LocalInstance local) throws IOException {
        var wrapper = (ObjectNode) OBJECT_MAPPER.readTree(local.getInstance().getJson());
        // Legacy manifests store the description under meta, while the app renders info.description.
        var info = wrapper.withObject("/instance/info");
        if (!info.hasNonNull("description")) info.put("description", local.getInstance().getDescription());
        wrapper.put("key", local.getKey());
        wrapper.set("status", OBJECT_MAPPER.valueToTree(InstanceLaunchService.status(local)));
        return wrapper;
    }

    @GetMapping({"/instance", "/instances", "/instance/", "/instances/"})
    public ObjectNode instances(@RequestParam(name = "refresh", defaultValue = "false") boolean refresh) throws IOException {
        if (refresh) manager().reload();
        var result = OBJECT_MAPPER.createObjectNode();
        var keys = result.putArray("keys");
        var values = result.putArray("values");
        for (LocalInstance local : manager().getInstances().values()) {
            values.add(summary(local));
            keys.add(local.getPath());
        }
        String lastId = NEXApplication.getInstance().getLocalSettings().getLastInstanceId();
        if (lastId != null) {
            var last = manager().getInstance(lastId);
            if (last != null) result.put("lastKey", last.getKey());
        }
        return result.put("scheme", "LEGACY");
    }

    @GetMapping("/instances/status")
    public Map<String, InstanceLaunchService.Status> statuses() {
        var result = new HashMap<String, InstanceLaunchService.Status>();
        manager().getInstances().values().forEach(i -> result.put(i.getKey(), InstanceLaunchService.status(i)));
        return result;
    }

    @PostMapping("/instances/{key}/launch")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public InstanceLaunchService.Status launch(@PathVariable String key) {
        synchronized (InstanceLaunchService.class) {
            try {
                return InstanceLaunchService.start(instance(key));
            } catch (IllegalStateException ex) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage());
            }
        }
    }

    @PostMapping("/instances/{key}/folder")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void folder(@PathVariable String key) throws IOException {
        var directory = Path.of(instance(key).getPath());
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The system file manager is unavailable.");
        }
        Desktop.getDesktop().open(directory.toFile());
    }

    private static final List<String> LAUNCH_SETTINGS = List.of("fullscreen", "width", "height", "memory",
            "jvmArgs", "envArgs", "environment", "javaVersion");

    // A missing value inherits the current application setting. Empty lists and maps are explicit overrides.
    public record GameSettings(Boolean fullscreen, Integer width, Integer height, Integer memory,
                               List<String> jvmArgs, List<String> envArgs, Map<String, String> environment,
                               String javaVersion) {
        static GameSettings read(LocalInstance i) {
            return new GameSettings(i.isFullscreen(), i.getWidth(), i.getHeight(), i.getMemory(),
                    i.getJvmArgs(), i.getEnvArgs(), i.getEnvironment(), i.getJavaSelection());
        }

        static GameSettings defaults() {
            var s = NEXApplication.getInstance().getLocalSettings();
            return new GameSettings(s.getDefaultMinecraftFullscreen(), s.getDefaultMinecraftWindowWidth(),
                    s.getDefaultMinecraftWindowHeight(), s.getDefaultMinecraftMemory(), s.getDefaultMinecraftJVMArgs(),
                    s.getDefaultMinecraftEnvArgs(), s.getDefaultMinecraftEnvironment(), s.getDefaultMinecraftJavaVersion());
        }
    }

    private List<Map<String, String>> servers(Path directory) {
        var result = new ArrayList<Map<String, String>>();
        var file = directory.resolve("servers.dat").toFile();
        if (file.isFile()) {
            try {
                var root = (CompoundTag) NBTUtil.read(file).getTag();
                for (var entry : root.getListTag("servers").asCompoundTagList()) {
                    result.add(Map.of("name", entry.getString("name"), "address", entry.getString("ip")));
                }
            } catch (Exception ex) {
                NEXApplication.getLogger().err("Cannot read Minecraft server list: " + ex.getMessage());
            }
        }
        return result;
    }

    @GetMapping("/instances/{key}")
    public ObjectNode details(@PathVariable String key) {
        var stored = instance(key);
        var directory = Path.of(stored.getPath());
        var local = new LocalInstance(directory.resolve("zyneonInstance.json").toString());
        var result = OBJECT_MAPPER.createObjectNode();
        result.put("path", local.getPath());
        result.put("about", local.getAbout());
        result.put("recommendedJava", JavaUtilities.defaultMajor(MinecraftVersionUtils.getType(local.getInstance().getMinecraftVersion())));
        result.set("settings", OBJECT_MAPPER.valueToTree(GameSettings.read(local)));
        result.set("defaults", OBJECT_MAPPER.valueToTree(GameSettings.defaults()));
        var overrides = result.putArray("overrides");
        LAUNCH_SETTINGS.stream().filter(field -> local.getSettings().has("settings." + field)).forEach(overrides::add);
        result.set("contents", OBJECT_MAPPER.valueToTree(local.getContentsByPathMap().values().stream()
                .sorted(Comparator.comparing(item -> item.path().toLowerCase(Locale.ROOT))).toList()));
        result.set("servers", OBJECT_MAPPER.valueToTree(servers(directory)));
        return result;
    }

    static void validateArgs(List<String> args) {
        if (args == null || args.size() > 256 || args.stream().anyMatch(a -> a == null || a.indexOf(0) >= 0 || a.length() > 8192)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid launch arguments.");
        }
    }

    static void validateEnvironment(Map<String, String> variables) {
        if (variables == null || variables.size() > 256 || variables.entrySet().stream().anyMatch(e ->
                e.getKey().isEmpty() || e.getKey().indexOf('=') >= 0 || e.getKey().indexOf(0) >= 0 || e.getValue() == null ||
                        e.getValue().indexOf(0) >= 0 || e.getValue().length() > 32767)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid environment variable name or value.");
        }
    }

    @PutMapping("/instances/{key}/settings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public synchronized void settings(@PathVariable String key, @RequestBody GameSettings values) throws IOException {
        if (values.width() != null && (values.width() < 1 || values.width() > 65535)
                || values.height() != null && (values.height() < 1 || values.height() > 65535)
                || values.memory() != null && values.memory() < 256) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter valid dimensions and at least 256 MiB of memory.");
        }
        if (values.jvmArgs() != null) validateArgs(values.jvmArgs());
        if (values.envArgs() != null) validateArgs(values.envArgs());
        if (values.environment() != null) validateEnvironment(values.environment());
        if (values.javaVersion() != null && !Set.of("auto", "8", "17", "21", "25").contains(values.javaVersion())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a configured Java runtime.");
        }
        writeSettings(instance(key), values);
    }

    @DeleteMapping("/instances/{key}/settings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public synchronized void defaults(@PathVariable String key) throws IOException {
        writeSettings(instance(key), null);
    }

    private void writeSettings(LocalInstance local, GameSettings settings) throws IOException {
        Path file = Path.of(local.getPath(), "zyneonSettings.json");
        var root = Files.exists(file) ? (ObjectNode) OBJECT_MAPPER.readTree(file.toFile()) : OBJECT_MAPPER.createObjectNode();
        ObjectNode node = root.withObject("/settings");
        node.remove(LAUNCH_SETTINGS);
        if (settings != null) {
            ObjectNode selected = OBJECT_MAPPER.valueToTree(settings);
            selected.fields().forEachRemaining(field -> {
                if (!field.getValue().isNull()) node.set(field.getKey(), field.getValue());
            });
        }
        var temp = Files.createTempFile(file.getParent(), ".settings-", ".tmp");
        try {
            OBJECT_MAPPER.writeValue(temp.toFile(), root);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        manager().reload();
    }

    @DeleteMapping("/instances/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public synchronized void delete(@PathVariable String key) throws IOException {
        synchronized (InstanceLaunchService.class) {
            var local = instance(key);
            if (InstanceLaunchService.status(local).busy()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Close Minecraft before removing this instance.");
            }
            var directory = Path.of(local.getPath()).toRealPath();
            var root = Path.of(NEXApplication.getInstance().getLocalSettings().getDefaultMinecraftPath()).toRealPath();
            if (!root.equals(directory.getParent()) || Files.isSymbolicLink(Path.of(local.getPath()))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Instance folder is outside the configured library.");
            }
            // ReadableZynstance (legacy dependency) releases its manifest reader through the JVM cleaner.
            // Rename the whole directory before deletion so a failed removal never exposes a partial instance.
            Path trash = Files.createTempDirectory(root, ".nex-remove-");
            Path removed = trash.resolve("instance");
            try {
                LocalInstance.moveFile(directory, removed);
                FileUtils.deleteDirectory(removed.toFile());
            } finally {
                if (!Files.exists(removed)) Files.deleteIfExists(trash);
                manager().reload();
            }
            InstanceLaunchService.forget(local);
        }
    }

    @GetMapping("/instances/versions")
    public List<String> versions(@RequestParam String loader, @RequestParam(required = false) String minecraft) {
        if (!LOADERS.contains(loader)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown loader.");
        if (minecraft != null) {
            requireVersion(minecraft);
            return switch (loader) {
                case "fabric" -> Verget.getFabricVersions(true, minecraft);
                case "forge" -> Verget.getForgeVersions(minecraft);
                case "neoforge" -> Verget.getNeoForgeVersions(minecraft);
                case "quilt" -> Verget.getQuiltVersions(minecraft);
                default -> List.of();
            };
        }
        return switch (loader) {
            case "fabric" -> Verget.getFabricGameVersions(true);
            case "forge" -> Verget.getForgeGameVersions();
            case "neoforge" -> Verget.getNeoForgeGameVersions();
            case "quilt" -> Verget.getQuiltGameVersions(true);
            case "experimental" -> Verget.getMinecraftVersions(MinecraftVerget.Filter.EXPERIMENTAL);
            default -> Verget.getMinecraftVersions(MinecraftVerget.Filter.RELEASES);
        };
    }

    public record CreateInstance(String name, String loader, String minecraft, String loaderVersion) {}

    private void requireVersion(String version) {
        if (version == null || !version.matches("[a-zA-Z0-9][a-zA-Z0-9._+ -]{0,100}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid version.");
        }
    }

    @PostMapping("/instances")
    @ResponseStatus(HttpStatus.CREATED)
    public synchronized ObjectNode create(@RequestBody CreateInstance input) throws IOException {
        if (input.name() == null || input.name().isBlank() || input.name().length() > 100
                || input.loader() == null || !LOADERS.contains(input.loader())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter an instance name and select a loader.");
        }
        requireVersion(input.minecraft());
        if (!Set.of("vanilla", "experimental").contains(input.loader())) requireVersion(input.loaderVersion());
        var name = input.name().trim();
        var slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-");
        var manager = manager();
        var root = Path.of(NEXApplication.getInstance().getLocalSettings().getDefaultMinecraftPath()).toRealPath();
        // Keep the display name independent of file-system restrictions and duplicate names.
        String id = slug + "-" + UUID.randomUUID().toString().substring(0, 8);
        var directory = Files.createDirectory(root.resolve(id));
        try {
            var file = directory.resolve("zyneonInstance.json");
            var builder = new ZynstanceBuilder(new InstanceJsonStorage(file.toFile()));
            builder.setName(name);
            builder.setId(id);
            builder.setVersion("1.0");
            builder.setMinecraftVersion(input.minecraft());
            builder.setSummary("Custom Minecraft instance");
            builder.setDescription("");
            if (MicrosoftAuthenticator.isLoggedIn()) builder.setAuthors(new ArrayList<>(List.of(MicrosoftAuthenticator.getUsername())));
            builder.setEditable(true);
            builder.setHidden(false);
            PackFiles.setLoader(builder, input.loader(), input.loaderVersion());
            builder.createFile();
            var local = new LocalInstance(file.toString());
            var result = summary(local);
            manager.addInstance(local);
            return result;
        } catch (RuntimeException | IOException ex) {
            FileUtils.deleteDirectory(directory.toFile());
            throw ex;
        }
    }
}
