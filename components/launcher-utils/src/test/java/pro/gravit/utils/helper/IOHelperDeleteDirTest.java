package pro.gravit.utils.helper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class IOHelperDeleteDirTest {
    @TempDir
    Path tempDirectory;

    @Test
    void movesSymlinksWithoutMovingTheirTargets() throws IOException {
        Path outside = Files.createDirectories(tempDirectory.resolve("outside-move"));
        Path protectedFile = Files.writeString(outside.resolve("keep.txt"), "keep");
        Path source = Files.createDirectories(tempDirectory.resolve("move-source"));
        Path target = tempDirectory.resolve("move-target");
        try {
            Files.createSymbolicLink(source.resolve("linked-directory"), outside);
        } catch (UnsupportedOperationException | SecurityException e) {
            assumeTrue(false, "Symbolic links are unavailable: " + e.getMessage());
        } catch (IOException e) {
            assumeTrue(false, "Unable to create symbolic links on this platform: " + e.getMessage());
        }

        IOHelper.move(source, target);

        assertTrue(Files.exists(protectedFile), "moving a link must not move files from its target");
        assertTrue(Files.isSymbolicLink(target.resolve("linked-directory")));
    }

    @Test
    void deletesSymlinksWithoutFollowingThemOutsideTheRequestedTree() throws IOException {
        Path outside = Files.createDirectories(tempDirectory.resolve("outside"));
        Path protectedFile = Files.writeString(outside.resolve("keep.txt"), "keep");
        Path deleteRoot = Files.createDirectories(tempDirectory.resolve("delete"));
        Path link = deleteRoot.resolve("linked-directory");
        try {
            Files.createSymbolicLink(link, outside);
        } catch (UnsupportedOperationException | SecurityException e) {
            assumeTrue(false, "Symbolic links are unavailable: " + e.getMessage());
        } catch (IOException e) {
            assumeTrue(false, "Unable to create symbolic links on this platform: " + e.getMessage());
        }

        IOHelper.deleteDir(deleteRoot, true);

        assertFalse(Files.exists(deleteRoot));
        assertTrue(Files.exists(protectedFile), "deleting a linked directory must not traverse into its target");
        assertTrue(Files.isDirectory(outside));
    }
}
