package kg.attractor.sapargo.service;

import kg.attractor.sapargo.models.enums.ListingType;
import kg.attractor.sapargo.service.impl.OfferMapper;
import kg.attractor.sapargo.repository.AdminListingQueryRepository;
import kg.attractor.sapargo.repository.AdminListingQueryRepository.Row;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Service
public class ListingAvailabilityService {
    private final AdminListingQueryRepository listings;
    private final RestrictionService restrictions;

    public ListingAvailabilityService(AdminListingQueryRepository listings, RestrictionService restrictions) {
        this.listings = listings;
        this.restrictions = restrictions;
    }

    public Row get(ListingType type, UUID id, boolean lock) {
        if (lock) listings.lockListing(type, id);
        return rows(type, List.of(id)).stream().findFirst().orElseThrow(OfferMapper::notFound);
    }

    public boolean available(Row row) {
        return row.active() && row.removedAt() == null && !restrictions.isRestricted(row.authorId());
    }

    public List<UUID> visible(ListingType type, Collection<UUID> ids) {
        var rows = rows(type, ids).stream().filter(r -> r.active() && r.removedAt() == null).toList();
        if (rows.isEmpty()) return List.of();
        var hidden = restrictions.restrictedAmong(rows.stream().map(Row::authorId).distinct().toList());
        return rows.stream().filter(r -> !hidden.contains(r.authorId())).map(Row::id).toList();
    }

    private List<Row> rows(ListingType type, Collection<UUID> ids) {
        var now = OffsetDateTime.now(ZoneId.of("Asia/Bishkek"));
        return listings.byIds(type, ids, now, now.toLocalDate());
    }
}
