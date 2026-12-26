package pro.gravit.utils.helper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnpackHelperTest {
    @TempDir
    Path tempDir;

    @Test
    void zipExtractionRejectsEntriesOutsideTargetDirectory() throws IOException {
        Path archive = tempDir.resolve("traversal.zip");
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(archive))) {
            output.putNextEntry(new ZipEntry("../outside.txt"));
            output.write("escaped".getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }

        Path target = tempDir.resolve("extracted");
        Path escapedFile = tempDir.resolve("outside.txt");

        assertThrows(IOException.class, () -> UnpackHelper.unpackZipNoCheck(archive.toUri().toURL(), target));
        assertTrue(Files.isDirectory(target));
        assertFalse(Files.exists(escapedFile));
    }
}
