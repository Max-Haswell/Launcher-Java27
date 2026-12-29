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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LauncherBackendImplTest {
    @Test
    void pingCacheExpiresAfterCompletionWithoutRemovingANewerEntry() throws Exception {
        ConcurrentMap<UUID, CompletableFuture<String>> cache = new ConcurrentHashMap<>();
        UUID profileUUID = UUID.randomUUID();
        CompletableFuture<String> firstPing = new CompletableFuture<>();
        cache.put(profileUUID, firstPing);

        CompletableFuture<Void> expiration = LauncherBackendImpl.expirePingCacheEntry(cache, profileUUID, firstPing, 500);
        assertSame(firstPing, cache.get(profileUUID));
        firstPing.complete("first result");

        CompletableFuture<String> nextPing = new CompletableFuture<>();
        cache.put(profileUUID, nextPing);
        expiration.get(2, TimeUnit.SECONDS);

        assertSame(nextPing, cache.get(profileUUID));
    }

    @Test
    void completedPingCacheEntryExpires() throws Exception {
        ConcurrentMap<UUID, CompletableFuture<String>> cache = new ConcurrentHashMap<>();
        UUID profileUUID = UUID.randomUUID();
        CompletableFuture<String> future = CompletableFuture.completedFuture("ping result");
        cache.put(profileUUID, future);

        LauncherBackendImpl.expirePingCacheEntry(cache, profileUUID, future, 10)
                .get(2, TimeUnit.SECONDS);

        assertNull(cache.get(profileUUID));
    }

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
