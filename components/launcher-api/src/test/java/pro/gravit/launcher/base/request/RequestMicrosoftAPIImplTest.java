package pro.gravit.launcher.base.request;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RequestMicrosoftAPIImplTest {
    @Test
    void acceptsAccountWithAtLeastOneMinecraftEntitlement() {
        assertNull(RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("{\"items\":[{\"name\":\"game_minecraft\"}]}")));
    }

    @Test
    void rejectsAccountWithoutMinecraftEntitlements() {
        assertThrows(RequestException.class, () -> RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("{\"items\":[]}")));
    }

    @Test
    void rejectsMalformedOwnershipResponse() {
        assertThrows(RequestException.class, () -> RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("{}")));
        assertThrows(RequestException.class, () -> RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("null")));
    }
}
