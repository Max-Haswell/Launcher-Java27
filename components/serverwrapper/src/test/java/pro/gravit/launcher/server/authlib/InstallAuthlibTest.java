package pro.gravit.launcher.server.authlib;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallAuthlibTest {
    @TempDir
    Path tempDir;

    @Test
    void replacesArchiveWithoutDeletingOriginalFirst() throws IOException {
        Path original = Files.writeString(tempDir.resolve("library.jar"), "original");
        Path replacement = Files.writeString(Files.createTempFile(tempDir, "repacked-", ".tmp"), "replacement");

        InstallAuthlib.replaceRepackedFile(replacement, original);

        assertEquals("replacement", Files.readString(original));
        assertFalse(Files.exists(replacement));
    }

    @Test
    void failedReplacementLeavesExistingTargetIntact() throws IOException {
        Path target = Files.createDirectory(tempDir.resolve("not-a-file"));
        Path original = Files.writeString(target.resolve("existing.txt"), "preserve me");
        Path replacement = Files.writeString(Files.createTempFile(tempDir, "repacked-", ".tmp"), "replacement");

        assertThrows(IOException.class, () -> InstallAuthlib.replaceRepackedFile(replacement, target));

        assertEquals("preserve me", Files.readString(original));
        assertTrue(Files.exists(replacement));
    }
}
