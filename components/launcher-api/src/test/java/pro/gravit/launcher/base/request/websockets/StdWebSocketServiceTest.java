package pro.gravit.launcher.base.request.websockets;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.Launcher;
import pro.gravit.launcher.base.events.RequestEvent;
import pro.gravit.launcher.base.request.Request;
import pro.gravit.launcher.core.managers.GsonManager;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StdWebSocketServiceTest {
    @BeforeAll
    static void initializeGsonWhenNeeded() {
        if (Launcher.gsonManager == null) {
            Launcher.gsonManager = new GsonManager();
            Launcher.gsonManager.initGson();
        }
    }

    @Test
    void removesRequestFromPendingMapWhenSendingFailsSynchronously() throws Exception {
        StdWebSocketService service = new StdWebSocketService("ws://localhost:1/api");
        service.reconnectCallback = () -> {
            throw new IOException("simulated reconnect failure");
        };
        StubRequest request = new StubRequest();

        assertThrows(CompletionException.class, () -> service.request(request).join());

        Field futureMapField = StdWebSocketService.class.getDeclaredField("futureMap");
        futureMapField.setAccessible(true);
        Map<?, ?> futureMap = (Map<?, ?>) futureMapField.get(service);
        assertTrue(futureMap.isEmpty(), "a failed send must not leave a pending request entry");
    }

    private static class StubRequest extends Request<StubEvent> {
        @Override
        public String getType() {
            return "stub";
        }
    }

    private static class StubEvent extends RequestEvent {
        @Override
        public String getType() {
            return "stub";
        }
    }
}
