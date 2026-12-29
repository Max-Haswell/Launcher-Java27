package pro.gravit.launchserver.command.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityCheckCommandTest {
    @Test
    void parsesProcStatusIdsSeparatedByTabs() {
        assertFalse(SecurityCheckCommand.containsRootId("1000\t1000\t1000\t1000"));
        assertTrue(SecurityCheckCommand.containsRootId("1000\t0\t1000\t1000"));
        assertTrue(SecurityCheckCommand.containsRootId("1000\t1000\t0\t1000"));
    }

    @Test
    void parsesIdsSeparatedBySpaces() {
        assertFalse(SecurityCheckCommand.containsRootId("1000 1000 1000 1000"));
        assertTrue(SecurityCheckCommand.containsRootId("1000 1000 0 1000"));
    }
}
