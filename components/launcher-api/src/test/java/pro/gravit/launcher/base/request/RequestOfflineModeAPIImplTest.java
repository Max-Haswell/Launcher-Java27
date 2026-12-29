package pro.gravit.launcher.base.request;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.profiles.PlayerProfile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestOfflineModeAPIImplTest {
    @Test
    void offlineLoginUsesTheStandardUsernameBasedUuid() {
        RequestOfflineModeAPIImpl api = new RequestOfflineModeAPIImpl();

        var auth = api.auth("PlayerName", null).join();

        assertEquals(PlayerProfile.offlineUUID("PlayerName"), auth.user().getUUID());
        assertEquals(auth.user().getUUID(), api.getUserByUUID(auth.user().getUUID()).join().getUUID());
    }

    @Test
    void exitClearsTheCurrentOfflineUser() {
        RequestOfflineModeAPIImpl api = new RequestOfflineModeAPIImpl();
        api.auth("PlayerName", null).join();

        api.exit().join();

        assertTrue(api.getCurrentUser().isCompletedExceptionally());
    }

    @Test
    void restoredOfflineSessionKeepsTheSameUsernameBasedUuid() {
        RequestOfflineModeAPIImpl api = new RequestOfflineModeAPIImpl();
        api.auth("PlayerName", null).join();

        var restored = api.restore("PlayerName", true).join();

        assertEquals(PlayerProfile.offlineUUID("PlayerName"), restored.getUUID());
    }
}
