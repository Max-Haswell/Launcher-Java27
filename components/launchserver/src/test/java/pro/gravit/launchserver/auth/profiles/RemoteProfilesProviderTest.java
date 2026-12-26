package pro.gravit.launchserver.auth.profiles;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.Launcher;
import pro.gravit.launcher.core.managers.GsonManager;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RemoteProfilesProviderTest {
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
