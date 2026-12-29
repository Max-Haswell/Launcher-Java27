package pro.gravit.launchserver.auth.profiles;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pro.gravit.launcher.base.Launcher;
import pro.gravit.launcher.core.hasher.HashedDir;
import pro.gravit.launcher.core.managers.GsonManager;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteProfilesProviderTest {
    @TempDir
    Path tempDir;

    @BeforeAll
    static void initializeGsonWhenNeeded() {
        if (Launcher.gsonManager == null) {
            Launcher.gsonManager = new GsonManager();
            Launcher.gsonManager.initGson();
        }
    }

    @Test
    void encodesProfileNamesAsSingleUriPathSegments() {
        assertEquals("My%20Profile%2Fv2%2Ba", RemoteProfilesProvider.encodeProfileNamePathSegment("My Profile/v2+a"));
    }

    @Test
    void uploadActionDeletesSourceOnlyAfterSuccessfulRemoteUpload() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        server.setExecutor(executor);
        server.createContext("/profile/uploadfile", exchange -> {
            try (var input = exchange.getRequestBody()) {
                input.transferTo(OutputStream.nullOutputStream());
            }
            byte[] response = "{\"url\":\"https://cdn.example/sample.bin\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        Path source = Files.createDirectory(tempDir.resolve("upload"));
        Files.writeString(source.resolve("sample.bin"), "test payload");
        try {
            RemoteProfilesProvider provider = new RemoteProfilesProvider();
            provider.baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            provider.accessToken = "test-token";
            HashedDir result = new HashedDir();

            provider.execute(result, ProfilesProvider.ProfileAction.upload(source, "", true));

            assertTrue(Files.isDirectory(source));
            assertFalse(Files.exists(source.resolve("sample.bin")));
            assertTrue(result.tryFindRecursive("sample.bin").isFound());
        } finally {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void failedDefaultAssetsLookupDoesNotSilentlyReturnEmptyAssets() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        server.setExecutor(executor);
        server.createContext("/profile/unconnected/assets", exchange -> {
            byte[] response = "{\"code\":\"unavailable\",\"error\":\"asset service unavailable\"}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(503, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        try {
            RemoteProfilesProvider provider = new RemoteProfilesProvider();
            provider.baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            provider.accessToken = "test-token";

            assertThrows(RuntimeException.class, () -> provider.getUnconnectedDirectory("assets"));
        } finally {
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
