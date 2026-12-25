package pro.gravit.launchserver.binary;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class WindowsMsiBuilderWindowsTest {
    @TempDir
    Path tempDirectory;

    @Test
    void buildsExtractsAndSmokeRunsMsiLauncherAndBundledJavaRuntime() throws Exception {
        assumeTrue(System.getProperty("os.name", "").toLowerCase().contains("windows"));
        try {
            new ProcessBuilder("wix", "--version").redirectErrorStream(true).start().waitFor();
        } catch (Exception missingWix) {
            assumeTrue(false, "WiX CLI is not installed");
        }

        Path jlink = Path.of(System.getProperty("java.home"), "bin", "jlink.exe");
        assumeTrue(Files.isRegularFile(jlink), "A JDK with jlink is required for the real Windows runtime smoke test");
        Path javaHome = tempDirectory.resolve("jre-27-test-winX64");
        runAndRequireSuccess(new ProcessBuilder(jlink.toString(), "--add-modules", "java.base", "--strip-debug",
                "--no-header-files", "--no-man-pages", "--output", javaHome.toString()),
                Duration.ofMinutes(2), "jlink runtime creation");
        assertTrue(Files.isRegularFile(javaHome.resolve("bin/java.exe")), "jlink did not create java.exe");
        assertTrue(Files.isRegularFile(javaHome.resolve("bin/javaw.exe")), "jlink did not create javaw.exe");
        assertTrue(Files.isRegularFile(javaHome.resolve("bin/server/jvm.dll")), "jlink did not create jvm.dll");

        Path executable = tempDirectory.resolve("HaswellTest.exe");
        compileLauncherSmokeExe(executable);
        Path manifest = tempDirectory.resolve("prestarter-java27.json");
        Path icon = tempDirectory.resolve("haswell.ico");
        Path wixSource = tempDirectory.resolve("installer.wxs");
        Path msi = tempDirectory.resolve("HaswellTest.msi");
        Files.writeString(manifest, "{\"version\":\"27\",\"filename\":\"runtime.zip\",\"size\":1,\"sha256\":\"" + "0".repeat(64) + "\"}");
        try (InputStream input = WindowsMsiBuilder.class.getResourceAsStream("/pro/gravit/launchserver/haswell.ico")) {
            if (input == null) throw new AssertionError("Missing test icon resource");
            Files.copy(input, icon);
        }

        Files.writeString(wixSource, WindowsMsiBuilder.makeWixSource("Haswell.Test", "HaswellTest", "1.0.0",
                "{" + UUID.randomUUID() + "}", icon, executable, manifest, javaHome));
        Path wixLog = tempDirectory.resolve("wix-build.log");
        Process wix = new ProcessBuilder("wix", "build", wixSource.toString(), "-arch", "x64", "-ext",
                "WixToolset.Util.wixext", "-o", msi.toString()).redirectErrorStream(true)
                .redirectOutput(wixLog.toFile()).start();
        boolean exited = wix.waitFor(Duration.ofMinutes(2).toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
        if (!exited) {
            wix.destroyForcibly();
            throw new AssertionError("WiX build timed out; log: " + wixLog);
        }
        assertEquals(0, wix.exitValue(), "WiX failed: " + Files.readString(wixLog));
        assertTrue(Files.isRegularFile(msi) && Files.size(msi) > 0, "WiX did not create the MSI");

        Path extraction = WindowsMsiBuilder.createMsiValidationDirectory();
        try {
            WindowsMsiBuilder.validateMsiPayload(msi, "HaswellTest.exe", extraction,
                    tempDirectory.resolve("msi-validation.log"));
            Path extractedRoot = extraction.resolve("admin-image");
            Path extractedLauncher;
            try (var files = Files.walk(extractedRoot)) {
                extractedLauncher = files.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().equalsIgnoreCase("HaswellTest.exe"))
                        .findFirst().orElseThrow(() -> new AssertionError("Extracted MSI launcher EXE is missing"));
            }
            Path launcherMarker = tempDirectory.resolve("launcher-smoke.txt");
            runAndRequireSuccess(new ProcessBuilder(extractedLauncher.toString(), "--smoke", launcherMarker.toString()),
                    Duration.ofSeconds(20), "extracted launcher smoke run");
            assertEquals("launcher-smoke-ok", Files.readString(launcherMarker, StandardCharsets.UTF_8));

            Path extractedJava;
            try (var files = Files.walk(extractedRoot)) {
                extractedJava = files.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().equalsIgnoreCase("java.exe"))
                        .findFirst().orElseThrow(() -> new AssertionError("Extracted Java runtime executable is missing"));
            }
            String javaOutput = runAndRequireSuccess(new ProcessBuilder(extractedJava.toString(), "-version"),
                    Duration.ofSeconds(30), "extracted Java runtime smoke run");
            assertTrue(javaOutput.toLowerCase().contains("version"), "Extracted Java did not report its version: " + javaOutput);
        } finally {
            deleteTree(extraction);
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (Files.notExists(root)) return;
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }

    private void compileLauncherSmokeExe(Path output) throws Exception {
        Path source = tempDirectory.resolve("launcher-smoke.cs");
        Path script = tempDirectory.resolve("compile-launcher.ps1");
        Files.writeString(source, """
                using System;
                using System.IO;
                public static class MsiLauncherSmoke {
                    public static int Main(string[] args) {
                        if (args.Length != 2 || args[0] != "--smoke") return 2;
                        File.WriteAllText(args[1], "launcher-smoke-ok");
                        return 0;
                    }
                }
                """, StandardCharsets.UTF_8);
        Files.writeString(script, "$ErrorActionPreference = 'Stop'\n"
                + "Add-Type -TypeDefinition (Get-Content -LiteralPath $args[0] -Raw) -OutputType ConsoleApplication -OutputAssembly $args[1]\n",
                StandardCharsets.UTF_8);
        String outputText = runAndRequireSuccess(new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-File", script.toString(), source.toString(), output.toString()),
                Duration.ofSeconds(30), "launcher test EXE compilation");
        assertTrue(Files.isRegularFile(output), "PowerShell did not create the launcher test EXE: " + outputText);
    }

    private static String runAndRequireSuccess(ProcessBuilder builder, Duration timeout, String description) throws Exception {
        builder.redirectErrorStream(true);
        Process process = builder.start();
        boolean exited = process.waitFor(timeout.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
        if (!exited) {
            process.destroyForcibly();
            throw new AssertionError(description + " timed out");
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), description + " failed: " + output);
        return output;
    }
}
