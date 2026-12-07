package com.zyneonstudios.apex.nexapp.listeners;

import com.zyneonstudios.apex.nexapp.launchprocess.MinecraftVersionUtils;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.utilities.MicrosoftAuthenticator;
import com.zyneonstudios.nexus.instance.ZynstanceBuilder;
import com.zyneonstudios.verget.Verget;
import com.zyneonstudios.verget.minecraft.MinecraftVerget;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

record MinecraftInstanceCreator(String name, String loader, String minecraft, String loaderVersion) {
    private static final Set<String> LOADERS = Set.of("vanilla", "experimental", "fabric", "forge", "neoforge", "quilt");

    static List<String> versions(String loader, String minecraft) {
        if (minecraft.isEmpty()) {
            return switch (loader) {
                case "vanilla" -> Verget.getMinecraftVersions(MinecraftVerget.Filter.RELEASES);
                case "experimental" -> Verget.getMinecraftVersions(MinecraftVerget.Filter.EXPERIMENTAL);
                case "fabric" -> Verget.getFabricGameVersions(true);
                case "forge" -> Verget.getForgeGameVersions();
                case "neoforge" -> Verget.getNeoForgeGameVersions();
                case "quilt" -> Verget.getQuiltGameVersions(true);
                default -> List.of();
            };
        }
        if (!validVersion(minecraft)) return List.of();
        return switch (loader) {
            case "fabric" -> Verget.getFabricVersions(true, minecraft);
            case "forge" -> Verget.getForgeVersions(minecraft);
            case "neoforge" -> Verget.getNeoForgeVersions(minecraft);
            case "quilt" -> Verget.getQuiltVersions(minecraft);
            default -> List.of();
        };
    }

    static boolean validVersion(String version) {
        return version != null && version.matches("[A-Za-z0-9][A-Za-z0-9._+\\-]{0,95}");
    }

    String create() {
        if (name == null || name.isBlank() || name.length() > 80 || !LOADERS.contains(loader) || !validVersion(minecraft)
                || (!loader.equals("vanilla") && !loader.equals("experimental") && !validVersion(loaderVersion))) {
            throw new IllegalArgumentException("Invalid Minecraft instance details");
        }
        var app = NEXApplication.getInstance();
        Path root = Path.of(app.getLocalSettings().getDefaultMinecraftPath()).toAbsolutePath().normalize();
        // reload() uses the same lock while scanning for manifests.
        synchronized (app.getInstanceManager()) {
            try {
                Files.createDirectories(root);
                Path folder = newFolder(root);
                Path manifest = folder.resolve("zyneonInstance.json");
                try {
                    writeManifest(manifest, folder.getFileName().toString());
                } catch (RuntimeException e) {
                    try {
                        Files.deleteIfExists(manifest);
                        Files.deleteIfExists(folder);
                    } catch (IOException cleanup) {
                        e.addSuppressed(cleanup);
                    }
                    throw e;
                }
                return folder.toString().replace('\\', '/') + "/";
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private Path newFolder(Path root) throws IOException {
        String slug = name.strip().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        String base = slug.isEmpty() ? "minecraft" : "mc-" + slug;
        for (int copy = 1; ; copy++) {
            Path folder = root.resolve(copy == 1 ? base : base + "-" + copy);
            try {
                return Files.createDirectory(folder);
            } catch (FileAlreadyExistsException ignored) {
                // A second instance may have the same display name.
            }
        }
    }

    private void writeManifest(Path manifest, String id) {
        var builder = new ZynstanceBuilder(manifest.toFile());
        builder.setId(id);
        builder.setName(name.strip());
        builder.setMinecraftVersion(minecraft);
        builder.setSummary("This is an instance created by you!");
        String authorName = "Anonymous";
        if (MicrosoftAuthenticator.isLoggedIn()) {
            authorName = MicrosoftAuthenticator.getUsername();
            builder.setAuthors(new ArrayList<>(List.of(authorName)));
        }
        builder.setDescription("\n ## Welcome to your new instance!\n\nYou created this instance as **%author%** under the name **%name%**! Now you are free to **customize** your instance! **Manage mods, resource packs, shaders, worlds, and much more** - write your description and, if you like, **share it with your friends**! \n\n\n ## Manage resources\n\nUse the **tabs above** to **browse** installed resources and find and install new resources compatible with your instance, such as **mods, maps, resource packs, or shaders**. The resource manager also helps you to **update, deactivate, or delete** already installed resources. \n \n ## Settings \n \n In the top right, you will find the button with the gear icon. There you can change your instance settings. Things you can adjust there include: the Java version, the Java runtime and environment variables, the amount of RAM that should be available for your instance, and your personalization options such as the instance name, the description, summary, version, modloader, Minecraft version, images, and much more. You can also delete your instance in the settings. \n\n ## That's it! \n\n Now, we'll let you discover the rest yourself. Feel free to click around the program and get into the groove of creating and managing your own instances with the NEX App—or discover instances from other people via Discover!".replace("%author%",authorName).replace("%name%",name));
        switch (loader) {
            case "fabric" -> builder.setFabricVersion(loaderVersion);
            case "forge" -> {
                var type = MinecraftVersionUtils.getForgeType(minecraft);
                builder.setForgeType(type == null ? "NEW" : type.name());
                builder.setForgeVersion(loaderVersion);
            }
            case "neoforge" -> builder.setNeoForgeVersion(loaderVersion);
            case "quilt" -> builder.setQuiltVersion(loaderVersion);
        }
        builder.createFile();
    }
}
