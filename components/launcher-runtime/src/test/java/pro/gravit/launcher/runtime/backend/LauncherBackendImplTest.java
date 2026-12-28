package pro.gravit.launcher.runtime.backend;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.profiles.ClientProfileBuilder;
import pro.gravit.launcher.core.api.model.SelfUser;
import pro.gravit.launcher.core.api.model.Texture;
import pro.gravit.launcher.core.api.model.UserPermissions;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LauncherBackendImplTest {
    @Test
    void profileServerPingDoesNotReuseSingleServerPingAndCompletesForEmptyServerList() throws Exception {
        LauncherBackendImpl backend = new LauncherBackendImpl();
        var profile = new ClientProfileBuilder()
                .setUuid(UUID.randomUUID())
                .createClientProfile();

        var singleServerPing = backend.pingServer(profile);
        var profileServerPing = backend.pingProfileServers(profile);

        assertNotSame(singleServerPing, profileServerPing);
        ExecutionException failure = assertThrows(ExecutionException.class,
                () -> profileServerPing.get(5, TimeUnit.SECONDS));
        assertInstanceOf(IOException.class, failure.getCause());
    }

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
