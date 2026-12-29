package pro.gravit.launchserver.components;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbstractLimiterTest {
    @Test
    void allowsExactlyTheConfiguredNumberOfRequests() {
        AuthLimiterComponent limiter = new AuthLimiterComponent();
        limiter.rateLimit = 3;
        limiter.rateLimitMillis = 60_000;

        assertTrue(limiter.check("192.0.2.1"));
        assertTrue(limiter.check("192.0.2.1"));
        assertTrue(limiter.check("192.0.2.1"));
        assertFalse(limiter.check("192.0.2.1"));
    }

    @Test
    void enforcesTheLimitForConcurrentRequestsFromOneAddress() throws Exception {
        AuthLimiterComponent limiter = new AuthLimiterComponent();
        limiter.rateLimit = 25;
        limiter.rateLimitMillis = 60_000;
        int requestCount = 400;
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger admitted = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(8);
        List<Future<Void>> requests = new ArrayList<>(requestCount);
        try {
            for (int i = 0; i < requestCount; i++) {
                requests.add(executor.submit((Callable<Void>) () -> {
                    start.await();
                    if (limiter.check("192.0.2.2")) admitted.incrementAndGet();
                    return null;
                }));
            }
            start.countDown();
            for (Future<Void> request : requests) request.get();
        } finally {
            executor.shutdownNow();
        }

        assertEquals(limiter.rateLimit, admitted.get());
    }

    @Test
    void acceptsNullKeysWithoutFailing() {
        AuthLimiterComponent limiter = new AuthLimiterComponent();
        limiter.rateLimit = 1;
        limiter.rateLimitMillis = 60_000;

        assertTrue(limiter.check(null));
        assertFalse(limiter.check(null));
    }
}
