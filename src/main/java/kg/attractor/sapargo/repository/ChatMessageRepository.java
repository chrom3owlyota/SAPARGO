package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    Optional<ChatMessage> findByConversationIdAndSenderIdAndClientMessageId(UUID conversationId, UUID senderId,
                                                                            UUID clientMessageId);

    @Query("select m from ChatMessage m where m.conversationId = :conversationId order by m.id desc")
    List<ChatMessage> findLatest(@Param("conversationId") UUID conversationId, Pageable pageable);

    @Query("select m from ChatMessage m where m.conversationId = :conversationId and m.id < :before order by m.id desc")
    List<ChatMessage> findBefore(@Param("conversationId") UUID conversationId, @Param("before") long before,
                                 Pageable pageable);

    @Query("select m from ChatMessage m where m.conversationId = :conversationId and m.id > :after order by m.id asc")
    List<ChatMessage> findAfter(@Param("conversationId") UUID conversationId, @Param("after") long after,
                                Pageable pageable);

    @Query("select coalesce(max(m.id), 0L) from ChatMessage m where m.conversationId = :conversationId")
    long maxId(@Param("conversationId") UUID conversationId);
}