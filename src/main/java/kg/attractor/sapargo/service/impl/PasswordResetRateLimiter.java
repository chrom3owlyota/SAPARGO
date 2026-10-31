package kg.attractor.sapargo.service.impl;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class PasswordResetRateLimiter {
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final Map<String, Instant> lastRequests = new ConcurrentHashMap<>();

    public boolean tryAcquire(String email) {
        Instant now = Instant.now();
        Instant windowStart = now.minus(WINDOW);
        if (lastRequests.size() > CLEANUP_THRESHOLD) {
            lastRequests.values().removeIf(time -> time.isBefore(windowStart));
        }
        AtomicBoolean allowed = new AtomicBoolean(false);
        lastRequests.compute(email, (key, previous) -> {
            if (previous == null || !previous.isAfter(windowStart)) {
                allowed.set(true);
                return now;
            }
            return previous;
        });
        return allowed.get();
    }
}