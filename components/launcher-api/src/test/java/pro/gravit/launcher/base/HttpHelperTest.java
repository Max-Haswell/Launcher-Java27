package pro.gravit.launcher.base;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLSession;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpHelperTest {
    @Test
    void rejectsNonJsonResponseAndClosesItsBody() {
        AtomicBoolean bodyClosed = new AtomicBoolean();
        InputStream body = new InputStream() {
            @Override
            public int read() {
                return -1;
            }

            @Override
            public void close() {
                bodyClosed.set(true);
            }
        };
        HttpResponse<InputStream> response = new HttpResponse<>() {
            @Override
            public int statusCode() {
                return 502;
            }

            @Override
            public HttpRequest request() {
                return null;
            }

            @Override
            public Optional<HttpResponse<InputStream>> previousResponse() {
                return Optional.empty();
            }

            @Override
            public HttpHeaders headers() {
                return HttpHeaders.of(Map.of("Content-Type", List.of("text/html")), (name, value) -> true);
            }

            @Override
            public InputStream body() {
                return body;
            }

            @Override
            public Optional<SSLSession> sslSession() {
                return Optional.empty();
            }

            @Override
            public URI uri() {
                return URI.create("https://example.invalid/");
            }

            @Override
            public HttpClient.Version version() {
                return HttpClient.Version.HTTP_1_1;
            }
        };

        assertThrows(RuntimeException.class, () -> new HttpHelper.BasicJsonHttpErrorHandler<>(Object.class).apply(response));
        assertTrue(bodyClosed.get());
    }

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
                    try (var responseBody = response.body()) {
                        responseBody.transferTo(java.io.OutputStream.nullOutputStream());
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
