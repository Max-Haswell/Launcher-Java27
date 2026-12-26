package pro.gravit.launchserver.auth.updates;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pro.gravit.launcher.base.Launcher;
import pro.gravit.launcher.core.managers.GsonManager;
import pro.gravit.launcher.core.api.features.CoreFeatureAPI;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteUpdatesProviderTest {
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
    void uploadsArtifactFromFileAndValidatesSuccessResponse() throws Exception {
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        server.setExecutor(executor);
        server.createContext("/updates/upload/JAR", exchange -> {
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
            byte[] response = "{\"url\":\"https://cdn.example/launcher.jar\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        try {
            byte[] artifact = new byte[]{0, 1, 2, 3, (byte) 0xff};
            Path artifactPath = Files.write(tempDir.resolve("launcher.jar"), artifact);
            RemoteUpdatesProvider provider = new RemoteUpdatesProvider();
            provider.baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            provider.accessToken = "test-token";

            provider.pushUpdate(List.of(new UpdatesProvider.UpdateUploadInfo(artifactPath,
                    CoreFeatureAPI.UpdateVariant.JAR, null)));

            assertTrue(contentType.get().startsWith("multipart/form-data; boundary="));
            assertEquals("Bearer test-token", authorization.get());
            assertTrue(requestBody.get().contains(new String(artifact, StandardCharsets.ISO_8859_1)));
        } finally {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void uploadHttpErrorsAreReportedToTheCaller() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        server.setExecutor(executor);
        server.createContext("/updates/upload/JAR", exchange -> {
            byte[] response = "upload unavailable".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(503, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        try {
            Path artifactPath = Files.writeString(tempDir.resolve("failed.jar"), "artifact");
            RemoteUpdatesProvider provider = new RemoteUpdatesProvider();
            provider.baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            provider.accessToken = "test-token";

            IOException error = assertThrows(IOException.class, () -> provider.pushUpdate(List.of(
                    new UpdatesProvider.UpdateUploadInfo(artifactPath, CoreFeatureAPI.UpdateVariant.JAR, null))));
            assertTrue(error.getMessage().contains("HTTP 503"));
        } finally {
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
