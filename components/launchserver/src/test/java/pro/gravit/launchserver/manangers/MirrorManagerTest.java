package pro.gravit.launchserver.manangers;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pro.gravit.launcher.base.Launcher;
import pro.gravit.launcher.core.managers.GsonManager;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MirrorManagerTest {
    @BeforeAll
    static void initializeGsonWhenNeeded() {
        if (Launcher.gsonManager == null) {
            Launcher.gsonManager = new GsonManager();
            Launcher.gsonManager.initGson();
        }
    }

    @TempDir
    Path tempDir;

    @Test
    void zipDownloadRejectsEntriesOutsideExtractionDirectory() throws IOException {
        Path archive = tempDir.resolve("traversal.zip");
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(archive))) {
            output.putNextEntry(new ZipEntry("../outside.txt"));
            output.write("escaped".getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }

        Path extractionDirectory = tempDir.resolve("extracted");
        Path escapedFile = tempDir.resolve("outside.txt");
        MirrorManager manager = new MirrorManager();
        MirrorManager.Mirror mirror = new MirrorManager.Mirror(archive.toUri().toURL().toString());
        mirror.enabled = true;

        assertFalse(manager.downloadZip(mirror, extractionDirectory, ""));
        assertFalse(Files.exists(extractionDirectory), "failed extraction must not leave a partial target directory");
        assertFalse(Files.exists(escapedFile));
    }

    @Test
    void zipDownloadFallsBackAfterFailedExtraction() throws IOException {
        Path invalidArchive = tempDir.resolve("invalid.zip");
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(invalidArchive))) {
            output.putNextEntry(new ZipEntry("../outside.txt"));
            output.write("escaped".getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }
        Path validArchive = tempDir.resolve("valid.zip");
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(validArchive))) {
            output.putNextEntry(new ZipEntry("inside.txt"));
            output.write("downloaded".getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }

        MirrorManager manager = new MirrorManager();
        manager.addMirror(invalidArchive.toUri().toString());
        manager.addMirror(validArchive.toUri().toString());
        Path extractionDirectory = tempDir.resolve("fallback-extracted");

        manager.downloadZip(extractionDirectory, "");

        assertEquals("downloaded", Files.readString(extractionDirectory.resolve("inside.txt")));
        assertFalse(Files.exists(tempDir.resolve("outside.txt")));
    }

    @Test
    void jsonRequestFallsBackAfterAnHttpErrorResponse() throws IOException {
        ExecutorService serverExecutor = Executors.newSingleThreadExecutor();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/primary", exchange -> {
            byte[] response = "{\"error\":\"unavailable\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(503, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.createContext("/fallback", exchange -> {
            byte[] response = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            MirrorManager manager = new MirrorManager();
            manager.addMirror(baseUrl + "/primary");
            manager.addMirror(baseUrl + "/fallback");

            var result = manager.jsonRequest(null, "GET", "");

            assertEquals("{\"ok\":true}", result.toString());
        } finally {
            server.stop(0);
            serverExecutor.shutdownNow();
        }
    }
}
