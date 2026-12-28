package com.labs.retry;

import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;

class CircuitBreakerPaymentTest {

    static class MutableClock extends Clock {
        private final AtomicLong millis;
        private final ZoneId zone;

        MutableClock(long startMs) {
            this(startMs, ZoneOffset.UTC);
        }

        private MutableClock(long startMs, ZoneId zone) {
            this.millis = new AtomicLong(startMs);
            this.zone = zone;
        }

        void advanceMs(long delta) {
            millis.addAndGet(delta);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(millis.get(), zone);
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }

        @Override
        public long millis() {
            return millis.get();
        }
    }

    @Test
    void opensCircuitAndRecoversThroughHalfOpen() {
        var clock = new MutableClock(1_000_000L);
        var cb = new SimpleCircuitBreaker(2, 5_000L, 1, clock);

        var failingClient = new DownstreamClient(10, true);
        var service = new PaymentService(failingClient, cb);

        service.chargeGood("tx-1", 0, 100);
        service.chargeGood("tx-2", 0, 100);
        assertEquals(SimpleCircuitBreaker.State.OPEN, cb.getState());

        int callsBeforeBlock = failingClient.getCalls();
        String blocked = service.chargeGood("tx-3", 2, 100);
        assertEquals("FALLBACK_CIRCUIT_OPEN:tx-3", blocked);
        assertEquals(callsBeforeBlock, failingClient.getCalls());

        clock.advanceMs(5_000L);
        var healthyClient = new DownstreamClient(10, false);
        var recoveredService = new PaymentService(healthyClient, cb);

        String ok = recoveredService.chargeGood("tx-4", 0, 100);
        assertEquals("OK:tx-4", ok);
        assertEquals(SimpleCircuitBreaker.State.CLOSED, cb.getState());
    }
}
