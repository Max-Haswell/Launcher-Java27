package pro.gravit.launcher.base;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DownloaderTest {
    @TempDir
    Path tempDirectory;

    @Test
    void failsTheBatchWhenAnyFileFails() throws Exception {
        HttpServer server = startServer();
        ExecutorService executor = Executors.newFixedThreadPool(3);
        Path existingFailedTarget = tempDirectory.resolve("missing.bin");
        Files.writeString(existingFailedTarget, "previous valid contents");
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            var files = List.of(
                    new Downloader.SizedFile("/ok-one", "one.bin"),
                    new Downloader.SizedFile("/missing", "missing.bin"),
                    new Downloader.SizedFile("/ok-two", "two.bin"));

            var future = Downloader.newDownloader(executor)
                    .downloadFiles(files, baseUrl, tempDirectory, null, executor, 3);

            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> future.get(10, TimeUnit.SECONDS));
            assertTrue(failure.getCause().getMessage().contains("1 of 3 files"));
            assertEquals("previous valid contents", Files.readString(existingFailedTarget),
                    "an HTTP error body must not overwrite the existing target");
        } finally {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void treatsNotModifiedAsFailedSingleFileDownload() throws Exception {
        HttpServer server = startServer();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Path cachedFile = tempDirectory.resolve("cached.bin");
        Files.writeString(cachedFile, "existing cached contents");
        try {
            URI notModified = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/not-modified");
            var future = Downloader.downloadFile(notModified, cachedFile, executor).getFuture();

            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> future.get(10, TimeUnit.SECONDS));
            assertTrue(failure.getCause().getMessage().contains("code 304"));
            assertEquals("existing cached contents", Files.readString(cachedFile),
                    "a non-success response must not truncate the existing file");
        } finally {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void cancelStopsTheActiveRequestAndDoesNotStartQueuedFiles() throws Exception {
        CountDownLatch firstRequestStarted = new CountDownLatch(1);
        AtomicInteger requestCount = new AtomicInteger();
        ExecutorService serverExecutor = Executors.newFixedThreadPool(3);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/", exchange -> {
            requestCount.incrementAndGet();
            exchange.sendResponseHeaders(200, 1);
            firstRequestStarted.countDown();
            try {
                Thread.sleep(1500);
                exchange.getResponseBody().write(1);
            } catch (IOException ignored) {
                // The client cancelled the response.
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        server.start();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            var files = List.of(
                    new Downloader.SizedFile("/one", "one.bin"),
                    new Downloader.SizedFile("/two", "two.bin"),
                    new Downloader.SizedFile("/three", "three.bin"));
            Downloader downloader = Downloader.downloadList(files, baseUrl, tempDirectory, null, executor, 1);

            assertTrue(firstRequestStarted.await(5, TimeUnit.SECONDS));
            downloader.cancel();
            assertTrue(downloader.isCanceled());
            assertThrows(CancellationException.class,
                    () -> downloader.getFuture().get(5, TimeUnit.SECONDS));
            Thread.sleep(200);
            assertEquals(1, requestCount.get(), "cancellation must not schedule another file");
        } finally {
            server.stop(0);
            serverExecutor.shutdownNow();
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsDownloadPathsThatEscapeTheTargetDirectory() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        AtomicInteger requestCount = new AtomicInteger();
        server.createContext("/escape", exchange -> {
            requestCount.incrementAndGet();
            respond(exchange, 200, "must not be downloaded");
        });
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            String escapedName = "outside-" + java.util.UUID.randomUUID() + ".bin";
            var future = Downloader.newDownloader(executor).downloadFiles(
                    List.of(new Downloader.SizedFile("/escape", "../" + escapedName)),
                    baseUrl, tempDirectory, null, executor, 1);

            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> future.get(5, TimeUnit.SECONDS));
            assertTrue(failure.getCause().getMessage().contains("escapes the target directory"));
            assertEquals(0, requestCount.get(), "invalid paths must be rejected before making a request");
            assertTrue(!java.nio.file.Files.exists(tempDirectory.getParent().resolve(escapedName)));
        } finally {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void acceptsBareRelativeTargetForSingleFileDownload() throws Exception {
        HttpServer server = startServer();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Path target = Path.of("downloader-test-" + java.util.UUID.randomUUID() + ".bin");
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/ok-one";
            Downloader downloader = Downloader.newDownloader(executor);
            downloader.downloadFile(url, target, null, executor).get(10, TimeUnit.SECONDS);
            assertEquals("one", java.nio.file.Files.readString(target));
        } finally {
            java.nio.file.Files.deleteIfExists(target);
            server.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsNonPositiveWorkerCount() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            assertThrows(IllegalArgumentException.class, () -> Downloader.newDownloader(executor)
                    .downloadFiles(List.of(), null, tempDirectory, null, executor, 0));
        } finally {
            executor.shutdownNow();
        }
    }

    private HttpServer startServer() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok-one", exchange -> respond(exchange, 200, "one"));
        server.createContext("/ok-two", exchange -> respond(exchange, 200, "two"));
        server.createContext("/missing", exchange -> respond(exchange, 404, "missing"));
        server.createContext("/not-modified", exchange -> respond(exchange, 304, ""));
        server.start();
        return server;
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, status == 304 ? -1 : bytes.length);
        if (status != 304) {
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        } else {
            exchange.close();
        }
    }
}
