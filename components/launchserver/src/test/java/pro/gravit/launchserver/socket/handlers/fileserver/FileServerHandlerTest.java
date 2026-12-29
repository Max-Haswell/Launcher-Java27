package pro.gravit.launchserver.socket.handlers.fileserver;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileServerHandlerTest {
    @TempDir
    Path tempDir;

    @Test
    void resolvesOnlyFilesInsideBaseIncludingSymlinkTargets() throws IOException {
        Path base = Files.createDirectory(tempDir.resolve("public"));
        Path internalFile = Files.writeString(base.resolve("ok.txt"), "ok");
        Path outsideFile = Files.writeString(tempDir.resolve("secret.txt"), "secret");

        assertEquals(internalFile.toRealPath(), FileServerHandler.resolvePathWithinBase(base, "ok.txt"));
        assertThrows(AccessDeniedException.class,
                () -> FileServerHandler.resolvePathWithinBase(base, "../secret.txt"));

        try {
            Files.createSymbolicLink(base.resolve("leak.txt"), outsideFile);
        } catch (UnsupportedOperationException | IOException | SecurityException unavailable) {
            return; // Symlink creation is not available on every Windows runner.
        }
        assertThrows(AccessDeniedException.class,
                () -> FileServerHandler.resolvePathWithinBase(base, "leak.txt"));
    }

    @Test
    void directoryRedirectStaysOnTheServerOrigin() {
        assertEquals("/assets/", FileServerHandler.directoryRedirectPath("//assets"));
        assertEquals("/", FileServerHandler.directoryRedirectPath(""));
        assertEquals("/assets/", FileServerHandler.directoryRedirectPath("\\\\assets"));
        assertEquals("/assets%3Fdownload%3D1/", FileServerHandler.directoryRedirectPath("assets?download=1"));
    }

    @Test
    void malformedIfModifiedSinceDoesNotBreakFileRequests() {
        assertTrue(!FileServerHandler.isNotModifiedSince("not-an-http-date", 1_700_000_000_000L));
        String validDate = FileServerHandler.dateFormatter.format(Instant.ofEpochMilli(1_700_000_000_000L));
        assertTrue(FileServerHandler.isNotModifiedSince(validDate, 1_700_000_000_999L));
    }

    @Test
    void escapesUserControlledDirectoryListingText() {
        String escaped = FileServerHandler.escapeHtml("<script>alert('x' & \"y\")</script>");
        assertEquals("&lt;script&gt;alert(&#39;x&#39; &amp; &quot;y&quot;)&lt;/script&gt;", escaped);
        assertTrue(!escaped.contains("<script>"));
    }
}
