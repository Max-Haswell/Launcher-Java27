package pro.gravit.launcher.runtime.client;

import org.junit.jupiter.api.Test;
import pro.gravit.utils.helper.IOHelper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerPingerTest {
    @Test
    void cacheExpiresAtTheConfiguredTimeout() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Instant justBeforeExpiry = now.minusMillis(IOHelper.SOCKET_TIMEOUT - 1L);
        Instant atExpiry = now.minusMillis(IOHelper.SOCKET_TIMEOUT);

        assertFalse(ServerPinger.isCacheExpired(justBeforeExpiry, now));
        assertTrue(ServerPinger.isCacheExpired(atExpiry, now));
    }

    @Test
    void missingCacheTimestampIsExpired() {
        assertTrue(ServerPinger.isCacheExpired(null, Instant.now()));
    }
}
