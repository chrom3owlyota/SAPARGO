package kg.attractor.sapargo.service;

import kg.attractor.sapargo.repository.CompletedTransportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class TransportStatisticsService {
    private final CompletedTransportRepository completed;

    public TransportStatisticsService(CompletedTransportRepository completed) {
        this.completed = completed;
    }

    public long completedBy(UUID userId) {
        return completed.countForUser(userId);
    }
}
