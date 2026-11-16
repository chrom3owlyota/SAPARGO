package kg.attractor.sapargo.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class CancellationPolicy {
    private final int periodDays;
    private final int countThreshold;
    private final int sharePercent;
    private final int shareMinOrders;

    public CancellationPolicy(@Value("${sapargo.cancellations.period-days:30}") int periodDays,
                              @Value("${sapargo.cancellations.count-threshold:3}") int countThreshold,
                              @Value("${sapargo.cancellations.share-percent:30}") int sharePercent,
                              @Value("${sapargo.cancellations.share-min-orders:5}") int shareMinOrders) {
        if (periodDays < 1 || countThreshold < 1 || sharePercent < 1 || sharePercent > 100 || shareMinOrders < 1) {
            throw new IllegalArgumentException("Invalid cancellation policy");
        }
        this.periodDays = periodDays;
        this.countThreshold = countThreshold;
        this.sharePercent = sharePercent;
        this.shareMinOrders = shareMinOrders;
    }

    public Duration period() {
        return Duration.ofDays(periodDays);
    }

    public int periodDays() {
        return periodDays;
    }

    public int countThreshold() {
        return countThreshold;
    }

    public int sharePercent() {
        return sharePercent;
    }

    public int shareMinOrders() {
        return shareMinOrders;
    }

    public boolean exceeds(long agreed, long cancelled) {
        if (cancelled < countThreshold) return false;
        long base = Math.max(agreed, cancelled);
        return base < shareMinOrders || cancelled * 100 >= (long) sharePercent * base;
    }

    public static int share(long agreed, long cancelled) {
        long base = Math.max(agreed, cancelled);
        return base == 0 ? 0 : (int) Math.round(cancelled * 100.0 / base);
    }
}