package pro.gravit.launchserver.auth.profiles;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class LocalProfilesProviderPathTest {
    @TempDir
    Path tempDirectory;

    @Test
    void resolvesProfileDataDirectoriesAsSingleChildren() throws Exception {
        Path updates = Files.createDirectories(tempDirectory.resolve("updates"));

        assertEquals(updates.resolve("profile-1"),
                LocalProfilesProvider.resolveUpdatesDirectory(updates, "profile-1"));
    }

    @Test
    void resolvesOnlyFilesContainedInTheProfileDirectory() throws Exception {
        Path source = Files.createDirectories(tempDirectory.resolve("source"));
        Files.writeString(source.resolve("client.jar"), "client");

        assertEquals(source.resolve("client.jar"),
                LocalProfilesProvider.resolveProfileFile(source, "client.jar"));
        assertThrows(IOException.class,
                () -> LocalProfilesProvider.resolveProfileFile(source, "../outside.txt"));
        assertThrows(IOException.class,
                () -> LocalProfilesProvider.resolveProfileFile(source, source.resolve("client.jar").toString()));
    }

    @Test
    void rejectsTraversalAbsoluteAndSymbolicLinkProfileDirectories() throws Exception {
        Path updates = Files.createDirectories(tempDirectory.resolve("updates"));
        Path outside = Files.createDirectories(tempDirectory.resolve("outside"));

        assertThrows(IOException.class,
                () -> LocalProfilesProvider.resolveUpdatesDirectory(updates, "../outside"));
        assertThrows(IOException.class,
                () -> LocalProfilesProvider.resolveUpdatesDirectory(updates, outside.toString()));
        try {
            Files.createSymbolicLink(updates.resolve("linked"), outside);
        } catch (UnsupportedOperationException | SecurityException e) {
            assumeTrue(false, "Symbolic links are unavailable: " + e.getMessage());
        } catch (IOException e) {
            assumeTrue(false, "Unable to create symbolic links on this platform: " + e.getMessage());
        }
        assertThrows(IOException.class,
                () -> LocalProfilesProvider.resolveUpdatesDirectory(updates, "linked"));
    }
}
