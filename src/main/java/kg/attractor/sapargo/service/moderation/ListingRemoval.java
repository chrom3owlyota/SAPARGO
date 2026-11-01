package kg.attractor.sapargo.service.moderation;

import kg.attractor.sapargo.models.User;
import java.util.List;

public record ListingRemoval(boolean changed, User author, String status, List<Runnable> closePending) {
    public static ListingRemoval unchanged(User author) {
        return new ListingRemoval(false, author, null, List.of());
    }
}
