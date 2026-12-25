package pro.gravit.launcher.runtime.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SystemPropertyHelperTest {
    @Test
    void readsBooleanSystemPropertyValueAndHonorsDefault() {
        String property = "launcher.test.boolean.property";
        String previous = System.getProperty(property);
        try {
            System.clearProperty(property);
            assertFalse(SystemPropertyHelper.getBoolean(property, false));
            assertTrue(SystemPropertyHelper.getBoolean(property, true));

            System.setProperty(property, "true");
            assertTrue(SystemPropertyHelper.getBoolean(property, false));
            System.setProperty(property, "false");
            assertFalse(SystemPropertyHelper.getBoolean(property, true));
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
        }
    }
}
