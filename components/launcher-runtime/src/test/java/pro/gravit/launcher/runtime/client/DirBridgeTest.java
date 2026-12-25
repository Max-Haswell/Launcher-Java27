package pro.gravit.launcher.runtime.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DirBridgeTest {
    @Test
    void readsBooleanSystemPropertyValueRatherThanUsingItAsAnotherPropertyName() {
        String property = "launcher.test.dirbridge.boolean";
        String previous = System.getProperty(property);
        try {
            System.clearProperty(property);
            assertFalse(DirBridge.isSystemPropertyEnabled(property, false));
            assertTrue(DirBridge.isSystemPropertyEnabled(property, true));

            System.setProperty(property, "true");
            assertTrue(DirBridge.isSystemPropertyEnabled(property, false));
            System.setProperty(property, "false");
            assertFalse(DirBridge.isSystemPropertyEnabled(property, true));
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
        }
    }
}
