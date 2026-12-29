package pro.gravit.launchserver;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LaunchServerTempPathTest {
    @Test
    void acceptsSinglePathComponents() {
        assertEquals("profile-build", LaunchServer.validateTempPathPart("profile-build"));
        assertEquals("jar", LaunchServer.validateTempPathPart("jar"));
    }

    @Test
    void rejectsPathTraversalComponents() {
        assertThrows(IllegalArgumentException.class,
                () -> LaunchServer.validateTempPathPart("../outside"));
        assertThrows(IllegalArgumentException.class,
                () -> LaunchServer.validateTempPathPart("nested/path"));
    }
}
