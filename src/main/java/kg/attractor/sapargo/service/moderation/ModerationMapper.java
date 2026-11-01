package kg.attractor.sapargo.service.moderation;

import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.enums.ListingType;
import java.math.BigDecimal;
import java.util.UUID;
import static kg.attractor.sapargo.service.impl.OfferMapper.money;

public final class ModerationMapper {
    private ModerationMapper() { }
    public static BigDecimal price(BigDecimal value) {
        return value == null ? null : money(value);
    }
    public static LocationResponse location(Location value) {
        return value == null ? null : new LocationResponse(value.getLabel(), value.getLatitude(), value.getLongitude(),
                value.getLocalityKey(), value.getLocalityName());
    }
    public static String link(ListingType type, UUID id) {
        String page = switch (type) {
            case TRIP -> "trip";
            case CARGO, ANIMALS -> "cargo";
            case PARCEL_ORDER -> "parcel";
            case RIDE_REQUEST -> "ride";
            case FREE_TRANSPORT -> "free-transport";
        };
        return "/details.html?type=" + page + "&id=" + id;
    }
}
