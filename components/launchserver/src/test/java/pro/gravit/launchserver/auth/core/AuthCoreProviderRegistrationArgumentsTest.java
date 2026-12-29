package pro.gravit.launchserver.auth.core;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.Launcher;
import pro.gravit.launcher.base.request.auth.password.AuthPlainPassword;
import pro.gravit.launcher.core.managers.GsonManager;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthCoreProviderRegistrationArgumentsTest {
    @BeforeAll
    static void initializeGsonWhenNeeded() {
        if (Launcher.gsonManager == null) {
            Launcher.gsonManager = new GsonManager();
            Launcher.gsonManager.initGson();
        }
    }

    @Test
    void registrationRequiresPasswordAsThirdArgument() {
        assertThrows(IllegalArgumentException.class,
                () -> AuthCoreProvider.parseRegistrationArguments(new String[]{"player", "player@example.test"}));
    }

    @Test
    void parsesPasswordAndOptionalDataFromTheirOwnArguments() {
        var registration = AuthCoreProvider.parseRegistrationArguments(new String[]{
                "player", "player@example.test", "plain-password", "{\"source\":\"test\"}"
        });

        assertEquals("player", registration.username());
        assertEquals("player@example.test", registration.email());
        assertInstanceOf(AuthPlainPassword.class, registration.password());
        assertEquals("plain-password", ((AuthPlainPassword) registration.password()).password);
        assertEquals(Map.of("source", "test"), registration.extraData());
    }

    @Test
    void optionalDataRemainsNullWhenNotProvided() {
        var registration = AuthCoreProvider.parseRegistrationArguments(new String[]{
                "player", "player@example.test", "plain-password"
        });

        assertNull(registration.extraData());
    }
}
