package pro.gravit.launcher.base.request;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RequestMicrosoftAPIImplTest {
    @Test
    void acceptsAccountWithRecognizedMinecraftEntitlements() {
        assertNull(RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("{\"items\":[{\"name\":\"game_minecraft\"}]}")));
        assertNull(RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("{\"items\":[{\"name\":\"product_minecraft\"}]}")));
    }

    @Test
    void rejectsEmptyAndUnrelatedEntitlements() {
        assertThrows(RequestException.class, () -> RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("{\"items\":[]}")));
        assertThrows(RequestException.class, () -> RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("{\"items\":[{\"name\":\"unrelated_product\"}]}")));
    }

    @Test
    void rejectsMalformedOwnershipResponse() {
        assertThrows(RequestException.class, () -> RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("{}")));
        assertThrows(RequestException.class, () -> RequestMicrosoftAPIImpl.requireMinecraftOwnership(
                JsonParser.parseString("null")));
    }
}
