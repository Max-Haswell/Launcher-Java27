package pro.gravit.launcher.base;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpHelperTest {
    @Test
    void synchronousSendRestoresInterruptStatus() throws Exception {
        CountDownLatch requestReceived = new CountDownLatch(1);
        ExecutorService serverExecutor = Executors.newSingleThreadExecutor();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/", exchange -> {
            requestReceived.countDown();
            try {
                Thread.sleep(3000);
                byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                try (var output = exchange.getResponseBody()) {
                    output.write(response);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) {
                // The interrupted client may close the connection before the response is written.
            } finally {
                exchange.close();
            }
        });
        server.start();
        AtomicBoolean interruptRestored = new AtomicBoolean();
        Thread requestThread = new Thread(() -> {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"))
                    .GET()
                    .build();
            try {
                HttpHelper.send(HttpClient.newHttpClient(), request, response -> {
                    try (var body = response.body()) {
                        body.transferTo(java.io.OutputStream.nullOutputStream());
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                    return new HttpHelper.HttpOptional<>(response.statusCode(), null, response.statusCode());
                });
            } catch (IOException e) {
                interruptRestored.set(Thread.currentThread().isInterrupted());
            }
        });
        try {
            requestThread.start();
            assertTrue(requestReceived.await(5, TimeUnit.SECONDS));
            requestThread.interrupt();
            requestThread.join(3000);

            assertFalse(requestThread.isAlive(), "interrupted HTTP request should return promptly");
            assertTrue(interruptRestored.get());
        } finally {
            requestThread.interrupt();
            server.stop(0);
            serverExecutor.shutdownNow();
        }
    }
}
