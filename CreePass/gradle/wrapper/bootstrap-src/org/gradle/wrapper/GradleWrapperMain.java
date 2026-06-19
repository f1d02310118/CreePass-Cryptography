package org.gradle.wrapper;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Minimal self-contained Gradle bootstrap used only to download and launch the declared distribution. */
public final class GradleWrapperMain {
    private static final int BUFFER = 64 * 1024;

    public static void main(String[] args) throws Exception {
        Path project = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
        Path propertiesPath = project.resolve("gradle/wrapper/gradle-wrapper.properties");
        if (!Files.isRegularFile(propertiesPath)) {
            fail("Missing " + propertiesPath);
        }

        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(propertiesPath)) {
            properties.load(in);
        }
        String distributionUrl = require(properties.getProperty("distributionUrl"), "distributionUrl");
        String expectedChecksum = require(properties.getProperty("distributionSha256Sum"), "distributionSha256Sum")
                .trim().toLowerCase(Locale.ROOT);
        URI distribution = URI.create(distributionUrl);
        String archiveName = Paths.get(distribution.getPath()).getFileName().toString();
        String folderName = archiveName.replaceFirst("\\.zip$", "");
        Path gradleHome = Paths.get(System.getProperty("user.home"), ".gradle", "wrapper", "dists",
                folderName, sha256(distributionUrl));
        Path installation = gradleHome.resolve(folderName);
        Path executable = installation.resolve("bin").resolve(isWindows() ? "gradle.bat" : "gradle");

        if (!Files.isRegularFile(executable)) {
            Files.createDirectories(gradleHome);
            Path archive = gradleHome.resolve(archiveName);
            Path partial = gradleHome.resolve(archiveName + ".part");
            if (Files.isRegularFile(archive) && !sha256File(archive).equals(expectedChecksum)) {
                Files.delete(archive);
            }
            if (!Files.isRegularFile(archive)) {
                System.out.println("Downloading " + distributionUrl);
                download(distribution.toURL(), partial);
                if (!sha256File(partial).equals(expectedChecksum)) {
                    Files.deleteIfExists(partial);
                    fail("Gradle distribution checksum mismatch");
                }
                moveAtomic(partial, archive);
            }
            Path temporary = gradleHome.resolve("unpack-" + UUID.randomUUID());
            Files.createDirectories(temporary);
            try {
                unzip(archive, temporary);
                Path extracted = temporary.resolve(folderName);
                if (!Files.isDirectory(extracted)) fail("Invalid Gradle distribution: " + archive);
                if (Files.exists(installation)) deleteRecursively(installation);
                moveAtomic(extracted, installation);
            } finally {
                deleteRecursively(temporary);
            }
        }

        if (!isWindows()) executable.toFile().setExecutable(true);
        List<String> command = new ArrayList<>();
        command.add(executable.toString());
        command.addAll(Arrays.asList(args));
        Process process = new ProcessBuilder(command)
                .directory(project.toFile())
                .inheritIO()
                .start();
        System.exit(process.waitFor());
    }

    private static void download(URL initial, Path target) throws Exception {
        URL current = initial;
        for (int redirects = 0; redirects < 10; redirects++) {
            URLConnection raw = current.openConnection();
            raw.setConnectTimeout(30_000);
            raw.setReadTimeout(60_000);
            raw.setRequestProperty("User-Agent", "CreePass-Gradle-Wrapper");
            if (raw instanceof HttpURLConnection http) {
                http.setInstanceFollowRedirects(false);
                int status = http.getResponseCode();
                if (status >= 300 && status < 400) {
                    String location = http.getHeaderField("Location");
                    if (location == null) fail("Redirect without Location from " + current);
                    current = current.toURI().resolve(location).toURL();
                    http.disconnect();
                    continue;
                }
                if (status < 200 || status >= 300) fail("Download failed with HTTP " + status);
            }
            try (InputStream in = new BufferedInputStream(raw.getInputStream(), BUFFER);
                 OutputStream out = new BufferedOutputStream(Files.newOutputStream(target,
                         StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING), BUFFER)) {
                byte[] buffer = new byte[BUFFER];
                long total = 0;
                int read;
                while ((read = in.read(buffer)) >= 0) {
                    out.write(buffer, 0, read);
                    total += read;
                    if ((total & ((8L * 1024 * 1024) - 1)) < BUFFER) {
                        System.out.printf(Locale.ROOT, "Downloaded %.1f MB%n", total / 1048576.0);
                    }
                }
            }
            return;
        }
        fail("Too many redirects while downloading Gradle");
    }

    private static void unzip(Path archive, Path destination) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(Files.newInputStream(archive)))) {
            ZipEntry entry;
            byte[] buffer = new byte[BUFFER];
            while ((entry = zip.getNextEntry()) != null) {
                Path output = destination.resolve(entry.getName()).normalize();
                if (!output.startsWith(destination)) throw new IOException("Unsafe ZIP entry: " + entry.getName());
                if (entry.isDirectory()) {
                    Files.createDirectories(output);
                } else {
                    Files.createDirectories(output.getParent());
                    try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(output))) {
                        int read;
                        while ((read = zip.read(buffer)) >= 0) out.write(buffer, 0, read);
                    }
                }
                zip.closeEntry();
            }
        }
    }

    private static void moveAtomic(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (var stream = Files.walk(path)) {
            stream.sorted(Comparator.reverseOrder()).forEach(item -> {
                try { Files.deleteIfExists(item); } catch (IOException ignored) { }
            });
        }
    }

    private static String sha256File(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file), BUFFER)) {
            byte[] buffer = new byte[BUFFER];
            int read;
            while ((read = in.read(buffer)) >= 0) digest.update(buffer, 0, read);
        }
        StringBuilder result = new StringBuilder(64);
        for (byte value : digest.digest()) result.append(String.format("%02x", value & 0xff));
        return result.toString();
    }

    private static String sha256(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < 12; i++) result.append(String.format("%02x", digest[i]));
        return result.toString();
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private static String require(String value, String name) {
        if (value == null || value.isBlank()) fail("Missing " + name + " in gradle-wrapper.properties");
        return value;
    }

    private static void fail(String message) {
        System.err.println("ERROR: " + message);
        System.exit(1);
        throw new IllegalStateException(message);
    }
}
