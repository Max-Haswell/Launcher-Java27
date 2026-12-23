package pro.gravit.launcher.base.profiles;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.core.hasher.FileNameMatcher;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientProfileUpdateMatcherTest {
    @Test
    void optionsTxtIsExcludedFromUpdatesAndVerification() {
        ClientProfile profile = new ClientProfileBuilder()
                .setUpdate(List.of(""))
                .setUpdateVerify(List.of(""))
                .createClientProfile();
        FileNameMatcher matcher = profile.getClientUpdateMatcher();

        assertFalse(matcher.shouldUpdate(List.of("options.txt")));
        assertFalse(matcher.shouldVerify(List.of("options.txt")));
        assertTrue(matcher.shouldVerify(List.of("mods", "example.jar")));
    }
}
