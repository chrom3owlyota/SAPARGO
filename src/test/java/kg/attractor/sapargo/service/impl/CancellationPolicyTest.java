package kg.attractor.sapargo.service.impl;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class CancellationPolicyTest {
    private final CancellationPolicy policy = new CancellationPolicy(30, 3, 30, 5);

    @Test
    void countThresholdMustBeReached() {
        assertFalse(policy.exceeds(2, 2));
        assertTrue(policy.exceeds(3, 3));
    }

    @Test
    void shareIsIgnoredBelowMinimumOrders() {
        assertTrue(policy.exceeds(4, 3));
    }

    @Test
    void shareThresholdAppliesFromMinimumOrders() {
        assertTrue(policy.exceeds(10, 3));
        assertFalse(policy.exceeds(11, 3));
        assertFalse(policy.exceeds(100, 5));
        assertTrue(policy.exceeds(10, 4));
    }

    @Test
    void cancellationsWithoutAgreedOrdersAreHandled() {
        assertTrue(policy.exceeds(0, 3));
        assertEquals(100, CancellationPolicy.share(0, 3));
        assertEquals(0, CancellationPolicy.share(0, 0));
        assertEquals(27, CancellationPolicy.share(11, 3));
    }

    @Test
    void periodComesFromSettings() {
        assertEquals(Duration.ofDays(30), policy.period());
    }

    @Test
    void invalidSettingsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new CancellationPolicy(0, 3, 30, 5));
        assertThrows(IllegalArgumentException.class, () -> new CancellationPolicy(30, 3, 101, 5));
    }
}