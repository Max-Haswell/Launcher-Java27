package pro.gravit.launchserver.auth.core.openid;

import org.junit.jupiter.api.Test;
import pro.gravit.launchserver.socket.Client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenIDStateStoreTest {
    @Test
    void stateIsBoundToItsClientAndCanOnlyBeConsumedOnce() {
        OpenIDStateStore store = new OpenIDStateStore();
        Client initiatingClient = new Client();
        Client otherClient = new Client();
        String state = store.issue(initiatingClient);

        assertNotNull(state);
        assertFalse(store.consume(otherClient, state));
        assertFalse(store.consume(initiatingClient, "wrong-state"));
        assertTrue(store.consume(initiatingClient, state));
        assertFalse(store.consume(initiatingClient, state));
    }

    @Test
    void rejectsMissingClientOrState() {
        OpenIDStateStore store = new OpenIDStateStore();
        assertFalse(store.consume(null, "state"));
        assertFalse(store.consume(new Client(), null));
    }
}
