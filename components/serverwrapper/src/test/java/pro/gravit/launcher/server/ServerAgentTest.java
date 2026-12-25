package pro.gravit.launcher.server;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerAgentTest {
    @Test
    void parsesAutoloadLibrariesPropertyValueAndSupportsLegacyPropertyName() {
        assertFalse(ServerAgent.isAutoloadLibrariesEnabled(null, null));
        assertTrue(ServerAgent.isAutoloadLibrariesEnabled("true", null));
        assertFalse(ServerAgent.isAutoloadLibrariesEnabled("false", "true"));
        assertTrue(ServerAgent.isAutoloadLibrariesEnabled(null, "true"));
    }
}
