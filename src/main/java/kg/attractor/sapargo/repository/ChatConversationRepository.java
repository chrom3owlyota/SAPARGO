package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.ChatConversation;
import kg.attractor.sapargo.models.enums.OrderType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ChatConversationRepository extends JpaRepository<ChatConversation, UUID> {
    Optional<ChatConversation> findByOrderTypeAndOrderId(OrderType orderType, UUID orderId);
}