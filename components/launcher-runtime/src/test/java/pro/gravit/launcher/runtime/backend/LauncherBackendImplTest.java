package pro.gravit.launcher.runtime.backend;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.core.api.model.SelfUser;
import pro.gravit.launcher.core.api.model.Texture;
import pro.gravit.launcher.core.api.model.UserPermissions;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LauncherBackendImplTest {
    @Test
    void returnsAuthorizedUsernameWithoutRecursing() throws Exception {
        LauncherBackendImpl backend = new LauncherBackendImpl();
        SelfUser user = new SelfUser() {
            @Override
            public String getUsername() {
                return "TestPlayer";
            }

            @Override
            public UUID getUUID() {
                return UUID.randomUUID();
            }

            @Override
            public Map<String, Texture> getAssets() {
                return Map.of();
            }

            @Override
            public Map<String, String> getProperties() {
                return Map.of();
            }

            @Override
            public String getAccessToken() {
                return "unused";
            }

            @Override
            public UserPermissions getPermissions() {
                return null;
            }
        };
        Field selfUserField = LauncherBackendImpl.class.getDeclaredField("selfUser");
        selfUserField.setAccessible(true);
        selfUserField.set(backend, user);

        assertEquals("TestPlayer", backend.getUsername());
    }
}
