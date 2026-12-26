package pro.gravit.launcher.base;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DownloaderTest {
    @TempDir
    Path tempDirectory;

    @Test
    void failsTheBatchWhenAnyFileFails() throws Exception {
        HttpServer server = startServer();
        ExecutorService executor = Executors.newFixedThreadPool(3);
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
        } finally {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    @Test
    void treatsNotModifiedAsFailedSingleFileDownload() throws Exception {
        HttpServer server = startServer();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            URI notModified = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/not-modified");
            var future = Downloader.downloadFile(notModified, tempDirectory.resolve("cached.bin"), executor).getFuture();

            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> future.get(10, TimeUnit.SECONDS));
            assertTrue(failure.getCause().getMessage().contains("code 304"));
        } finally {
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
