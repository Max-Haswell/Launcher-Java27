package pro.gravit.launcher.runtime.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class LauncherUpdaterWindowsTest {
    @TempDir
    Path tempDirectory;

    @Test
    void windowsHelperWaitsForTheLockedLauncherExeThenReplacesAndStartsIt() throws Exception {
        assumeTrue(System.getProperty("os.name", "").toLowerCase().contains("windows"));

        Path launcher = tempDirectory.resolve("launcher.exe");
        Path update = tempDirectory.resolve("launcher-new.exe");
        Path ready = tempDirectory.resolve("launcher-ready.txt");
        Path release = tempDirectory.resolve("release-launcher.txt");
        Path restarted = tempDirectory.resolve("updated-launcher-started.txt");
        compileWindowsExe(launcher, """
                using System;
                using System.IO;
                using System.Threading;
                public static class LauncherTestProgram {
                    public static int Main(string[] args) {
                        if (args.Length > 0 && args[0] == "--hold") {
                            File.WriteAllText(args[1], "ready");
                            while (!File.Exists(args[2])) Thread.Sleep(25);
                        }
                        return 0;
                    }
                }
                """);
        compileWindowsExe(update, """
                using System;
                using System.IO;
                public static class UpdatedLauncherTestProgram {
                    public static int Main(string[] args) {
                        File.WriteAllText(Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "updated-launcher-started.txt"), "started");
                        return 0;
                    }
                }
                """);
        byte[] updatedDigest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(update));

        Process launcherProcess = new ProcessBuilder(launcher.toString(), "--hold", ready.toString(), release.toString())
                .redirectErrorStream(true).start();
        Path helperLog = Path.of(System.getProperty("java.io.tmpdir"), "Launcher-update-" + launcherProcess.pid() + ".log");
        Files.deleteIfExists(helperLog);
        try {
            waitForFile(ready, Duration.ofSeconds(15), "the target launcher EXE did not start");
            LauncherUpdater.updateWindowsExecutableAfterExit(update, launcher, launcherProcess.pid());
            Files.writeString(release, "exit", StandardCharsets.UTF_8);

            long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            while (System.nanoTime() < deadline) {
                if (!launcherProcess.isAlive() && Files.exists(restarted)
                        && MessageDigest.isEqual(updatedDigest, MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(launcher)))
                        && Files.exists(helperLog)
                        && Files.readString(helperLog, StandardCharsets.UTF_8).contains("Updated launcher started successfully")) {
                    waitForUpdaterProcessesToExit(Files.readString(helperLog, StandardCharsets.UTF_8));
                    assertTrue(launcherProcess.waitFor(10, TimeUnit.SECONDS), "the original launcher process was not reaped");
                    closeProcessStreams(launcherProcess);
                    return;
                }
                Thread.sleep(100);
            }
            String log = Files.exists(helperLog) ? Files.readString(helperLog, StandardCharsets.UTF_8) : "no helper log was written";
            throw new AssertionError("Windows updater did not replace and start the target EXE in time: " + log);
        } finally {
            if (launcherProcess.isAlive()) {
                launcherProcess.destroyForcibly();
                launcherProcess.waitFor(10, TimeUnit.SECONDS);
            }
            closeProcessStreams(launcherProcess);
        }
    }

    @Test
    void helperScriptHasRetriesAndDiagnosticLogging() {
        String script = LauncherUpdater.windowsUpdateScript();
        assertTrue(script.contains("Wait-Process"));
        assertTrue(script.contains("Replacement attempt"));
        assertTrue(script.contains("Launcher process has exited"));
        assertTrue(script.contains("Updated launcher started successfully"));
    }

    private static void waitForUpdaterProcessesToExit(String log) throws Exception {
        Matcher helper = Pattern.compile("Helper PID (\\d+)").matcher(log);
        Matcher updatedLauncher = Pattern.compile("Updated launcher started successfully; PID (\\d+)").matcher(log);
        assertTrue(helper.find(), "Updater helper PID was not written to its log");
        assertTrue(updatedLauncher.find(), "Updated launcher PID was not written to its log");
        waitForProcessExit(Long.parseLong(updatedLauncher.group(1)));
        waitForProcessExit(Long.parseLong(helper.group(1)));
    }

    private static void closeProcessStreams(Process process) {
        try {
            process.getInputStream().close();
        } catch (Exception ignored) {
        }
        try {
            process.getErrorStream().close();
        } catch (Exception ignored) {
        }
        try {
            process.getOutputStream().close();
        } catch (Exception ignored) {
        }
    }

    private static void waitForProcessExit(long pid) throws Exception {
        ProcessHandle.of(pid).filter(ProcessHandle::isAlive).ifPresent(process -> {
            try {
                process.onExit().get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new RuntimeException("Updater process " + pid + " did not exit before test cleanup", e);
            }
        });
    }

    private void compileWindowsExe(Path output, String source) throws Exception {
        Path sourceFile = tempDirectory.resolve(output.getFileName() + ".cs");
        Path compileScript = tempDirectory.resolve(output.getFileName() + ".ps1");
        Files.writeString(sourceFile, source, StandardCharsets.UTF_8);
        Files.writeString(compileScript,
                "$ErrorActionPreference = 'Stop'\n"
                        + "Add-Type -TypeDefinition (Get-Content -LiteralPath $args[0] -Raw) -OutputType ConsoleApplication -OutputAssembly $args[1]\n",
                StandardCharsets.UTF_8);
        Process compile = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-File", compileScript.toString(), sourceFile.toString(), output.toString())
                .redirectErrorStream(true).start();
        boolean exited = compile.waitFor(30, java.util.concurrent.TimeUnit.SECONDS);
        if (!exited) {
            compile.destroyForcibly();
            throw new AssertionError("Timed out compiling Windows updater test EXE");
        }
        String outputText = new String(compile.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(compile.exitValue() == 0 && Files.isRegularFile(output), "Could not compile Windows test EXE: " + outputText);
    }

    private static void waitForFile(Path file, Duration timeout, String message) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (Files.exists(file)) return;
            Thread.sleep(50);
        }
        throw new AssertionError(message);
    }
}
