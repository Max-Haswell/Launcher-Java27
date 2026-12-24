package pro.gravit.launcher.runtime.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class LauncherUpdaterWindowsTest {
    @TempDir
    Path tempDirectory;

    @Test
    void windowsHelperWaitsAndReplacesAndRestartsExecutable() throws Exception {
        assumeTrue(System.getProperty("os.name", "").toLowerCase().contains("windows"));

        Path dirWithSpaces = Files.createDirectory(tempDirectory.resolve("update test directory"));
        Path executable = dirWithSpaces.resolve("launcher.cmd");
        Path update = dirWithSpaces.resolve("launcher-new.cmd");
        Path marker = dirWithSpaces.resolve("restarted.txt");
        String launcherScript = "@echo off\r\necho updated>\"" + marker + "\"\r\n";
        Files.writeString(executable, "@echo off\r\necho old>nul\r\n", StandardCharsets.UTF_8);
        Files.writeString(update, launcherScript, StandardCharsets.UTF_8);

        Process oldLauncher = new ProcessBuilder("cmd.exe", "/c", "timeout /t 3 /nobreak >nul").start();
        Path helperLog = Path.of(System.getProperty("java.io.tmpdir"), "Launcher-update-" + oldLauncher.pid() + ".log");
        Files.deleteIfExists(helperLog);
        LauncherUpdater.updateWindowsExecutableAfterExit(update, executable, oldLauncher.pid());

        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline) {
            if (Files.exists(marker) && Files.readString(executable, StandardCharsets.UTF_8).equals(launcherScript)
                    && Files.exists(helperLog)
                    && Files.readString(helperLog, StandardCharsets.UTF_8).contains("Updated launcher started successfully")) {
                return;
            }
            Thread.sleep(100);
        }

        String log = Files.exists(helperLog) ? Files.readString(helperLog, StandardCharsets.UTF_8) : "no helper log was written";
        throw new AssertionError("Windows updater did not replace and restart the executable in time: " + log);
    }

    @Test
    void helperScriptHasRetriesAndDiagnosticLogging() {
        String script = LauncherUpdater.windowsUpdateScript();
        assertTrue(script.contains("Wait-Process"));
        assertTrue(script.contains("Replacement attempt"));
        assertTrue(script.contains("Launcher process has exited"));
        assertTrue(script.contains("Updated launcher started successfully"));
    }
}
