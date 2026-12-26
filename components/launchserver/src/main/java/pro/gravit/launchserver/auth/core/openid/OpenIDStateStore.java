package pro.gravit.launchserver.auth.core.openid;

import pro.gravit.launchserver.socket.Client;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.UUID;

final class OpenIDStateStore {
    private static final Duration STATE_LIFETIME = Duration.ofMinutes(15);
    private final Map<Client, State> pendingStates = new WeakHashMap<>();

    String issue(Client client) {
        String value = UUID.randomUUID().toString();
        synchronized (pendingStates) {
            pendingStates.put(client, new State(value, Instant.now().plus(STATE_LIFETIME)));
        }
        return value;
    }

    boolean consume(Client client, String value) {
        if (client == null || value == null) {
            return false;
        }
        synchronized (pendingStates) {
            State expected = pendingStates.get(client);
            if (expected == null) {
                return false;
            }
            if (Instant.now().isAfter(expected.expiresAt)) {
                pendingStates.remove(client);
                return false;
            }
            boolean matches = MessageDigest.isEqual(
                    expected.value.getBytes(StandardCharsets.UTF_8),
                    value.getBytes(StandardCharsets.UTF_8));
            if (matches) {
                pendingStates.remove(client);
            }
            return matches;
        }
    }

    private record State(String value, Instant expiresAt) {
    }
}
