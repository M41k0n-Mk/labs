package com.labs.retry;

import org.junit.jupiter.api.Test;
import java.time.Clock;
import static org.junit.jupiter.api.Assertions.*;

class PaymentServiceTest {

    @Test
    void badPolicyMultipliesCallsOnFailure() {
        var client = new DownstreamClient(10, true);
        var cb = new SimpleCircuitBreaker(5, 5_000, 1, Clock.systemUTC());
        var service = new PaymentService(client, cb);

        assertThrows(RuntimeException.class, () -> service.chargeBad("tx-1", 3));
        assertEquals(4, client.getCalls());
    }

    @Test
    void goodPolicyBoundsLatencyAndFallsBack() {
        var client = new DownstreamClient(500, true);
        var cb = new SimpleCircuitBreaker(5, 5_000, 1, Clock.systemUTC());
        var service = new PaymentService(client, cb);

        long start = System.nanoTime();
        String result = service.chargeGood("tx-2", 1, 120);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertEquals("FALLBACK_QUEUED:tx-2", result);
        assertTrue(elapsedMs < 400, "Expected bounded latency, got " + elapsedMs + "ms");
    }
}
