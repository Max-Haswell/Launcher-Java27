package pro.gravit.launchserver.auth.profiles;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pro.gravit.launcher.core.hasher.HashedDir;
import pro.gravit.launchserver.auth.profiles.ProfilesProvider.ProfileAction;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalProfilesProviderTest {
    @TempDir
    Path tempDir;

    @Test
    void deleteActionRemovesRegularFilesAndNestedDirectories() throws IOException {
        Path nestedFile = tempDir.resolve("nested/file.txt");
        Files.createDirectories(nestedFile.getParent());
        Files.writeString(nestedFile, "remove me");

        LocalProfilesProvider.execute(new HashedDir(), tempDir,
                new ProfileAction(ProfileAction.ProfileActionType.DELETE, null, "nested", null, null, false));

        assertFalse(Files.exists(nestedFile));
        assertFalse(Files.exists(nestedFile.getParent()));
    }

    @Test
    void deleteActionRemovesARegularFile() throws IOException {
        Path file = tempDir.resolve("remove.txt");
        Files.writeString(file, "remove me");

        LocalProfilesProvider.execute(new HashedDir(), tempDir,
                new ProfileAction(ProfileAction.ProfileActionType.DELETE, null, "remove.txt", null, null, false));

        assertFalse(Files.exists(file));
    }

    @Test
    void updateActionCannotDeleteFilesOutsideTheUpdatesDirectory() throws IOException {
        Path updatesDir = tempDir.resolve("updates");
        Files.createDirectories(updatesDir);
        Path outsideFile = tempDir.resolve("outside.txt");
        Files.writeString(outsideFile, "keep me");

        assertThrows(IOException.class, () -> LocalProfilesProvider.execute(new HashedDir(), updatesDir,
                new ProfileAction(ProfileAction.ProfileActionType.DELETE, null, "../outside.txt", null, null, false)));

        assertTrue(Files.exists(outsideFile));
    }

    @Test
    void closesStreamAfterLocalFileUpload() throws IOException {
        byte[] payload = new byte[]{1, 2, 3, 4};
        AtomicBoolean closed = new AtomicBoolean();
        ByteArrayInputStream input = new ByteArrayInputStream(payload) {
            @Override
            public void close() throws IOException {
                closed.set(true);
                super.close();
            }
        };

        LocalProfilesProvider.execute(new HashedDir(), tempDir, ProfileAction.upload(() -> input, "assets/index.bin"));

        assertTrue(closed.get());
        assertArrayEquals(payload, Files.readAllBytes(tempDir.resolve("assets/index.bin")));
    }
}
