package pro.gravit.launcher.runtime.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LauncherUpdaterPrepareUpdateTest {
    @TempDir
    Path tempDir;

    @Test
    void deletesPartialUpdateWhenDownloadFails() throws Exception {
        Path launcher = tempDir.resolve("launcher.jar");
        Files.writeString(launcher, "current launcher");
        URL url = urlWithInput(() -> {
            throw new IOException("simulated download failure");
        });

        assertThrows(IOException.class, () -> LauncherUpdater.prepareUpdate(url, launcher, tempDir));

        assertNoUpdateTempFiles();
    }

    @Test
    void deletesDownloadedFileWhenServerReturnsCurrentLauncher() throws Exception {
        byte[] currentLauncher = "current launcher".getBytes();
        Path launcher = tempDir.resolve("launcher.jar");
        Files.write(launcher, currentLauncher);
        URL url = urlWithInput(() -> new ByteArrayInputStream(currentLauncher));

        assertThrows(IOException.class, () -> LauncherUpdater.prepareUpdate(url, launcher, tempDir));

        assertNoUpdateTempFiles();
    }

    @Test
    void keepsSuccessfullyPreparedUpdateForTheUpdater() throws Exception {
        byte[] currentLauncher = "current launcher".getBytes();
        byte[] updatedLauncher = "updated launcher".getBytes();
        Path launcher = tempDir.resolve("launcher.jar");
        Files.write(launcher, currentLauncher);
        URL url = urlWithInput(() -> new ByteArrayInputStream(updatedLauncher));

        Path update = LauncherUpdater.prepareUpdate(url, launcher, tempDir);

        assertTrue(Files.exists(update));
        assertArrayEquals(updatedLauncher, Files.readAllBytes(update));
        Files.delete(update);
    }

    private void assertNoUpdateTempFiles() throws IOException {
        try (var files = Files.list(tempDir)) {
            List<Path> updateFiles = files.filter(path -> path.getFileName().toString().startsWith("launcher-update-")).toList();
            assertTrue(updateFiles.isEmpty(), "failed update left temporary files: " + updateFiles);
        }
    }

    private static URL urlWithInput(InputStreamSupplier inputSupplier) throws Exception {
        return new URL(null, "test://launcher-update", new URLStreamHandler() {
            @Override
            protected URLConnection openConnection(URL url) {
                return new URLConnection(url) {
                    @Override
                    public void connect() {
                    }

                    @Override
                    public InputStream getInputStream() throws IOException {
                        return inputSupplier.get();
                    }
                };
            }
        });
    }

    @FunctionalInterface
    private interface InputStreamSupplier {
        InputStream get() throws IOException;
    }
}
