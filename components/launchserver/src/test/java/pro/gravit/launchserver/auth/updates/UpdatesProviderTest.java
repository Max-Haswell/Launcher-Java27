package pro.gravit.launchserver.auth.updates;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.core.api.features.CoreFeatureAPI;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdatesProviderTest {
    @Test
    void rejectsMissingSecretsAndMalformedHashesWithoutThrowing() throws Exception {
        TestProvider provider = new TestProvider();
        assertFalse(provider.verify(null, "salt", "token"));
        assertFalse(provider.verify("not-base64!", "salt", "token"));
        assertFalse(provider.verify("c2FtcGxl", "salt", null));
    }

    @Test
    void acceptsTheExpectedSecureHash() throws Exception {
        TestProvider provider = new TestProvider();
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest("token.salt".getBytes(StandardCharsets.UTF_8));
        String hash = Base64.getEncoder().encodeToString(digest);
        assertTrue(provider.verify(hash, "salt", "token"));
    }

    @Test
    void missingBuildSecretsMeansAnUpdateIsNeededInsteadOfThrowing() throws Exception {
        LocalUpdatesProvider provider = new LocalUpdatesProvider();
        var check = new UpdatesProvider.BuildSecretsCheck(null, null, new byte[]{1});

        assertFalse(provider.isCurrentBuild(check, null, new byte[]{1}));
        assertFalse(provider.isCurrentBuild(null, null, new byte[]{1}));
    }

    @Test
    void currentBuildRequiresBothValidTokenAndMatchingDigest() throws Exception {
        LocalUpdatesProvider provider = new LocalUpdatesProvider();
        byte[] hash = new byte[]{1, 2, 3};
        byte[] secureHashBytes = MessageDigest.getInstance("SHA-256")
                .digest("token.salt".getBytes(StandardCharsets.UTF_8));
        var check = new UpdatesProvider.BuildSecretsCheck(
                Base64.getEncoder().encodeToString(secureHashBytes), "salt", hash);
        var secrets = new UpdatesProvider.BuildSecrets("token", hash, null, null);

        assertTrue(provider.isCurrentBuild(check, secrets, hash));
        assertFalse(provider.isCurrentBuild(check, secrets, new byte[]{4}));
    }

    private static final class TestProvider extends UpdatesProvider {
        boolean verify(String hash, String salt, String token) {
            return checkSecureHash(hash, salt, token);
        }

        @Override
        public void pushUpdate(List<UpdateUploadInfo> files) throws IOException {
        }

        @Override
        public UpdateInfo checkUpdates(CoreFeatureAPI.UpdateVariant variant, BuildSecretsCheck buildSecretsCheck) {
            return null;
        }
    }
}
