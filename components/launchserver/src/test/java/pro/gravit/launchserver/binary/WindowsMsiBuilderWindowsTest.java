package pro.gravit.launchserver.binary;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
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
    void buildsAndExtractsMsiWithLauncherJavaRuntimeAndManifest() throws Exception {
        assumeTrue(System.getProperty("os.name", "").toLowerCase().contains("windows"));
        try {
            new ProcessBuilder("wix", "--version").redirectErrorStream(true).start().waitFor();
        } catch (Exception missingWix) {
            assumeTrue(false, "WiX CLI is not installed");
        }

        Path javaHome = Files.createDirectories(tempDirectory.resolve("jre-27-test-winX64"));
        Path javaw = Files.createDirectories(javaHome.resolve("bin")).resolve("javaw.exe");
        Path jvm = Files.createDirectories(javaHome.resolve("bin/server")).resolve("jvm.dll");
        Files.write(javaw, new byte[]{0x4d, 0x5a});
        Files.write(jvm, new byte[]{0x4d, 0x5a});

        Path executable = tempDirectory.resolve("HaswellTest.exe");
        Path manifest = tempDirectory.resolve("prestarter-java27.json");
        Path icon = tempDirectory.resolve("haswell.ico");
        Path wixSource = tempDirectory.resolve("installer.wxs");
        Path msi = tempDirectory.resolve("HaswellTest.msi");
        Files.write(executable, new byte[]{0x4d, 0x5a});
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

        WindowsMsiBuilder.validateMsiPayload(msi, "HaswellTest.exe", tempDirectory.resolve("extract"),
                tempDirectory.resolve("msi-validation.log"));
    }
}
