package com.zyneonstudios.apex.nexapp.utilities;

import com.zyneonstudios.apex.nexapp.launchprocess.MinecraftVersionUtils;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.nexus.utilities.system.OperatingSystem;
import fr.flowarg.azuljavadownloader.*;
import fr.theshark34.openlauncherlib.JavaUtil;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.UUID;

public class JavaUtilities {

    public static String getJavaVersion(String javaPath) {
        Path home = Path.of(javaPath);
        if (!Files.isRegularFile(home.resolve("bin/java")) && !Files.isRegularFile(home.resolve("bin/java.exe"))) return null;
        try (var reader = Files.newBufferedReader(home.resolve("release"))) {
            Properties release = new Properties();
            release.load(reader);
            String version = release.getProperty("JAVA_VERSION", "").replace("\"", "");
            if (version.startsWith("1.")) version = version.substring(2);
            var major = java.util.regex.Pattern.compile("^([0-9]+)").matcher(version);
            return major.find() ? major.group(1) : null;
        } catch (IOException e) {
            return null;
        }
    }

    public static synchronized boolean installJava(String version, String path) {
        File tempFolder = new File(NEXApplication.getInstance().getWorkingPath()+"/temp/");
        AzulJavaDownloader downloader = new AzulJavaDownloader();

        try {
            if(!tempFolder.exists()) {
                tempFolder.mkdirs();
            }

            AzulJavaArch arch;
            if(OperatingSystem.getArchitecture().equals(OperatingSystem.Architecture.arm64)) {
                arch = AzulJavaArch.AARCH64;
            } else {
                arch = AzulJavaArch.X64;
            }

            AzulJavaBuildInfo buildInfo;
            if(OperatingSystem.getType().equals(OperatingSystem.Type.Windows)) {
                buildInfo = downloader.getBuildInfo(new RequestedJavaInfo(version, AzulJavaType.JDK, AzulJavaOS.WINDOWS, arch));
            } else if(OperatingSystem.getType().equals(OperatingSystem.Type.macOS)) {
                buildInfo = downloader.getBuildInfo(new RequestedJavaInfo(version, AzulJavaType.JDK, AzulJavaOS.MACOS, arch));
            } else {
                buildInfo = downloader.getBuildInfo(new RequestedJavaInfo(version, AzulJavaType.JDK, AzulJavaOS.LINUX, arch));
            }
            Path javaPath = downloader.downloadAndInstall(buildInfo, tempFolder.toPath());

            if(path.equals("default")) {
                switch (version) {
                    case "8" -> path = NEXApplication.getInstance().getLocalSettings().getJava8Path();
                    case "17" -> path = NEXApplication.getInstance().getLocalSettings().getJava17Path();
                    case "21" -> path = NEXApplication.getInstance().getLocalSettings().getJava21Path();
                    case "25" -> path = NEXApplication.getInstance().getLocalSettings().getJava25Path();
                }
            }

            if (!version.equals(getJavaVersion(javaPath.toString()))) return false;
            Path dest = Path.of(path).toAbsolutePath().normalize();
            Path managed = Path.of(NEXApplication.getInstance().getWorkingPath(), "libs", "java-" + version).normalize();
            if (Files.exists(dest) && (!dest.equals(managed) || Files.isSymbolicLink(dest))) return false;
            Files.createDirectories(dest.getParent());
            fixPermissions(javaPath.toString());
            Path backup = null;
            if (Files.exists(dest)) {
                backup = dest.resolveSibling(dest.getFileName() + ".previous-" + UUID.randomUUID());
                Files.move(dest, backup);
            }
            try {
                FileUtils.moveDirectory(javaPath.toFile(), dest.toFile());
            } catch (IOException e) {
                if (backup != null && !Files.exists(dest)) Files.move(backup, dest);
                throw e;
            }
            if (backup != null) FileUtils.deleteQuietly(backup.toFile());
            return true;
        } catch (Exception e) {
            NEXApplication.getLogger().printErr("NEX","JAVA INSTALLER","Couldn't install Java "+version+"!",e.getMessage(), e.getStackTrace());
        }
        return false;
    }

    public static String defaultMajor(MinecraftVersionUtils.Type type) {
        return switch (type) {
            case VERY_OLD -> "8";
            case OLD -> "17";
            case SEMI_NEW -> "21";
            case NEW -> "25";
        };
    }

    public static void setJava(MinecraftVersionUtils.Type type) {
        setJava(defaultMajor(type));
    }

    public static void setJava(String major) {
        var settings = NEXApplication.getInstance().getLocalSettings();
        String home = switch (major) {
            case "8" -> settings.getJava8Path();
            case "17" -> settings.getJava17Path();
            case "21" -> settings.getJava21Path();
            case "25" -> settings.getJava25Path();
            default -> throw new IllegalArgumentException("Unsupported Java runtime: " + major);
        };
        boolean windows = OperatingSystem.getType() == OperatingSystem.Type.Windows;
        Path executable = Path.of(home, "bin", windows ? "java.exe" : "java").toAbsolutePath();
        if (!Files.isRegularFile(executable) && !installJava(major, home)) {
            throw new IllegalStateException("Could not install Java " + major + ". Check the runtime path in Settings.");
        }
        JavaUtil.setJavaCommand(executable.toString());
    }

    private static void fixPermissions(String path) {
        try {
            if(!OperatingSystem.getType().equals(OperatingSystem.Type.Windows)) {
                ProcessBuilder pb = new ProcessBuilder("chmod", "-R", "+x", path);
                Process process = pb.start();
                int exitCode = process.waitFor();
                if(exitCode != 0) {
                    throw new RuntimeException("Failed to execute chmod command: " + path);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
