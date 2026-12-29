package pro.gravit.launcher.base.request;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.Launcher;
import pro.gravit.launcher.core.api.method.password.AuthPlainPassword;
import pro.gravit.launcher.core.managers.GsonManager;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestFeatureHttpAPIImplTest {
    @BeforeAll
    static void initializeGsonWhenNeeded() {
        if (Launcher.gsonManager == null) {
            Launcher.gsonManager = new GsonManager();
            Launcher.gsonManager.initGson();
        }
    }

    @Test
    void restoredSelfUserExposesTheBearerAccessTokenNeededByTheGame() throws Exception {
        ExecutorService serverExecutor = Executors.newSingleThreadExecutor();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/auth/currentuser", exchange -> {
            byte[] response = ("{\"username\":\"TestPlayer\",\"uuid\":\"" + UUID.randomUUID()
                    + "\",\"assets\":{},\"properties\":{}}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        try {
            RequestFeatureHttpAPIImpl api = new RequestFeatureHttpAPIImpl(
                    "http://127.0.0.1:" + server.getAddress().getPort());

            var user = api.restore("launcher-game-token", true).join();

            assertEquals("launcher-game-token", user.getAccessToken());
        } finally {
            server.stop(0);
            serverExecutor.shutdownNow();
        }
    }

    @Test
    void failedUserFetchAfterRestoreClearsTheRestoredToken() throws Exception {
        AtomicInteger currentUserRequests = new AtomicInteger();
        ExecutorService serverExecutor = Executors.newSingleThreadExecutor();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/auth/currentuser", exchange -> {
            currentUserRequests.incrementAndGet();
            sendJson(exchange, 401, "{\"code\":\"unauthorized\",\"error\":\"Token expired\"}");
        });
        server.start();
        try {
            RequestFeatureHttpAPIImpl api = new RequestFeatureHttpAPIImpl(
                    "http://127.0.0.1:" + server.getAddress().getPort());

            assertThrows(CompletionException.class, () -> api.restore("expired-token", true).join());
            assertThrows(CompletionException.class, () -> api.getCurrentUser().join());
            assertEquals(1, currentUserRequests.get(), "the second call must fail locally as unauthorized");
        } finally {
            server.stop(0);
            serverExecutor.shutdownNow();
        }
    }

    @Test
    void failedUserFetchAfterAuthenticationClearsTheNewlyStoredToken() throws Exception {
        AtomicInteger currentUserRequests = new AtomicInteger();
        ExecutorService serverExecutor = Executors.newSingleThreadExecutor();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/auth/authorize", exchange -> sendJson(exchange, 200,
                "{\"accessToken\":\"access-token\",\"refreshToken\":\"refresh-token\",\"expireSeconds\":3600}"));
        server.createContext("/auth/currentuser", exchange -> {
            currentUserRequests.incrementAndGet();
            sendJson(exchange, 500, "{\"code\":\"server_error\",\"error\":\"Failed to load user\"}");
        });
        server.start();
        try {
            RequestFeatureHttpAPIImpl api = new RequestFeatureHttpAPIImpl(
                    "http://127.0.0.1:" + server.getAddress().getPort());

            assertThrows(CompletionException.class,
                    () -> api.auth("TestPlayer", new AuthPlainPassword("password")).join());
            assertThrows(CompletionException.class, () -> api.getCurrentUser().join());
            assertEquals(1, currentUserRequests.get(), "the second call must fail locally as unauthorized");
        } finally {
            server.stop(0);
            serverExecutor.shutdownNow();
        }
    }

    @Test
    void currentUserRequestPropagatesHttpErrors() throws Exception {
        ExecutorService serverExecutor = Executors.newSingleThreadExecutor();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/auth/currentuser", exchange -> {
            byte[] response = "{\"code\":\"unauthorized\",\"error\":\"Token expired\"}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(401, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        try {
            RequestFeatureHttpAPIImpl api = new RequestFeatureHttpAPIImpl(
                    "http://127.0.0.1:" + server.getAddress().getPort());

            assertThrows(CompletionException.class, () -> api.restore("expired-token", true).join());
        } finally {
            server.stop(0);
            serverExecutor.shutdownNow();
        }
    }

    @Test
    void completedLogoutDoesNotClearAReplacementSession() throws Exception {
        CountDownLatch logoutStarted = new CountDownLatch(1);
        CountDownLatch finishLogout = new CountDownLatch(1);
        AtomicReference<String> currentUserAuthorization = new AtomicReference<>();
        ExecutorService serverExecutor = Executors.newCachedThreadPool();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/auth/logout", exchange -> {
            logoutStarted.countDown();
            try {
                if (!finishLogout.await(5, TimeUnit.SECONDS)) {
                    sendJson(exchange, 500, "{\"code\":\"timeout\",\"error\":\"Test timeout\"}");
                    return;
                }
                sendEmptyResponse(exchange, 200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                sendJson(exchange, 500, "{\"code\":\"interrupted\",\"error\":\"Test interrupted\"}");
            }
        });
        server.createContext("/auth/currentuser", exchange -> {
            currentUserAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            sendJson(exchange, 200, "{\"username\":\"TestPlayer\",\"uuid\":\""
                    + UUID.randomUUID() + "\",\"assets\":{},\"properties\":{}}");
        });
        server.start();
        try {
            RequestFeatureHttpAPIImpl api = new RequestFeatureHttpAPIImpl(
                    "http://127.0.0.1:" + server.getAddress().getPort());
            api.restore("old-token", false).join();

            var logout = api.exit();
            assertTrue(logoutStarted.await(5, TimeUnit.SECONDS), "logout request should reach the server");
            api.restore("new-token", false).join();
            finishLogout.countDown();
            logout.join();

            api.getCurrentUser().join();
            assertEquals("Bearer new-token", currentUserAuthorization.get());
        } finally {
            finishLogout.countDown();
            server.stop(0);
            serverExecutor.shutdownNow();
        }
    }

    @Test
    void joinServerSendsGameTokenInBodyAndLauncherTokenAsBearerHeader() throws Exception {
        List<CapturedRequest> requests = new CopyOnWriteArrayList<>();
        ExecutorService serverExecutor = Executors.newCachedThreadPool();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/auth/joinserver/", exchange -> capture(exchange, requests));
        server.start();
        try {
            RequestFeatureHttpAPIImpl api = new RequestFeatureHttpAPIImpl(
                    "http://127.0.0.1:" + server.getAddress().getPort());
            api.restore("launcher-bearer-token", false).join();

            api.joinServer("TestPlayer", "minecraft-access-token", "server-session").join();
            UUID playerUUID = UUID.randomUUID();
            api.joinServer(playerUUID, "minecraft-access-token-2", "server-session-2").join();

            assertEquals(2, requests.size());
            assertTrue(requests.get(0).path.endsWith("/username"));
            assertTrue(requests.get(0).body.contains("minecraft-access-token"));
            assertTrue(requests.get(0).body.contains("TestPlayer"));
            assertEquals("Bearer launcher-bearer-token", requests.get(0).authorization);
            assertTrue(requests.get(1).path.endsWith("/uuid"));
            assertTrue(requests.get(1).body.contains("minecraft-access-token-2"));
            assertTrue(requests.get(1).body.contains(playerUUID.toString()));
            assertEquals("Bearer launcher-bearer-token", requests.get(1).authorization);
        } finally {
            server.stop(0);
            serverExecutor.shutdownNow();
        }
    }

    private static void sendEmptyResponse(HttpExchange exchange, int statusCode) throws IOException {
        exchange.sendResponseHeaders(statusCode, -1);
        exchange.close();
    }

    private static void sendJson(HttpExchange exchange, int statusCode, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(statusCode, response.length);
        try (var output = exchange.getResponseBody()) {
            output.write(response);
        }
    }

    private static void capture(HttpExchange exchange, List<CapturedRequest> requests) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        requests.add(new CapturedRequest(exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("Authorization"), body));
        byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, response.length);
        try (var output = exchange.getResponseBody()) {
            output.write(response);
        }
    }

    private record CapturedRequest(String path, String authorization, String body) {
    }
}
