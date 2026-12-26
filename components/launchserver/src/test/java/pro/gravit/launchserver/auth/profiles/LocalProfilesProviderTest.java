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
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalProfilesProviderTest {
    @TempDir
    Path tempDir;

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
