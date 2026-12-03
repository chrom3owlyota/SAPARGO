package kg.attractor.sapargo.dto;

import java.util.List;

public record ChatMessagePageResponse(List<ChatMessageResponse> items, boolean hasMore,
                                      long interlocutorLastReadMessageId) {
    public ChatMessagePageResponse(List<ChatMessageResponse> items, boolean hasMore) {
        this(items, hasMore, 0);
    }
}