package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.dto.MyActivityResponse;
import kg.attractor.sapargo.dto.PublicVehicleResponse;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.models.enums.BodyType;
import kg.attractor.sapargo.repository.MyActivityRepository.Row;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;

final class MyActivityMapper {
    private MyActivityMapper() { }

    static MyActivityResponse response(Row row) {
        JsonNode parent = row.parent();
        JsonNode entry = row.entry();
        String kind = row.kind();
        boolean free = kind.startsWith("free-");
        boolean offer = kind.endsWith("-offer");
        String type = activityType(kind, parent);
        String targetType = kind.equals("parcel-request") ? "trip" : type;
        String parentStatus = text(parent, "status");
        String status = row.publication() || kind.equals("free-pending") ? parentStatus : text(entry, "status");
        String statusType = statusType(kind, type);
        if (kind.equals("free-pending")) status = "PENDING";
        if (!row.active() && row.publication() && ("OPEN".equals(status) || "PUBLISHED".equals(status))) status = "EXPIRED";
        if (!row.active() && !row.publication() && ("PENDING".equals(status) || "WAITING_PRICE".equals(status) || "PRICE_OFFERED".equals(status))) {
            status = offer ? "NOT_SELECTED" : "CLOSED";
        }
        if (offer && "ACCEPTED".equals(status) && ("COMPLETED".equals(parentStatus) || "CANCELLED".equals(parentStatus))) {
            status = parentStatus;
            statusType = type.equals("parcel") ? "parcelOrder" : type.equals("animals") ? "cargo" : type;
        }

        String price;
        String priceKind;
        if (free) {
            price = entry != null && text(entry, "agreed_price") != null ? text(entry, "agreed_price")
                    : "NEGOTIABLE".equals(text(parent, "price_unit")) ? null : text(parent, "price");
            priceKind = "FREE_TRANSPORT";
        } else if (kind.equals("trip-publication")) {
            boolean parcelOnly = parent.path("offered_seats").asInt(0) == 0 && parent.path("allows_parcels").asBoolean(false);
            price = text(parent, parcelOnly ? "parcel_price" : "price_per_passenger");
            priceKind = parcelOnly ? "PARCEL" : "PER_PASSENGER";
        } else if (kind.equals("passenger")) {
            price = text(entry, "agreed_price") == null ? text(parent, "price_per_passenger") : text(entry, "agreed_price");
            priceKind = "AGREED";
        } else if (offer || kind.equals("parcel-request") || !entry.isNull()) {
            price = text(entry, "price");
            if (price == null && kind.equals("parcel-request")) price = text(parent, "parcel_price");
            priceKind = offer && !"ACCEPTED".equals(text(entry, "status")) ? "OFFERED" : "AGREED";
        } else {
            price = text(parent, type.equals("ride") ? "desired_price" : "budget");
            priceKind = type.equals("ride") ? "DESIRED" : "BUDGET";
        }
        UserSummaryResponse person = row.person().isNull() ? null
                : new UserSummaryResponse(uuid(row.person(), "id"), text(row.person(), "name"));
        String group = !row.active() ? "history" : row.priority() == 0 ? "attention" : row.priority() == 1 ? "agreed" : "waiting";
        String action = action(kind, group);
        String description = switch (kind) {
            case "free-pending" -> null;
            case "parcel-request", "free-request" -> text(entry, "description");
            case "cargo-publication", "cargo-offer" -> text(parent, "cargo_type");
            default -> text(parent, "description");
        };
        LocalDate date = date(kind.equals("free-request") ? text(entry, "requested_date") : text(parent, "delivery_date"));
        OffsetDateTime departureAt = time(parent, "departure_at");
        String deliveryTime = text(parent, "delivery_time");
        if (departureAt == null && date != null && deliveryTime != null) {
            departureAt = date.atTime(LocalTime.parse(deliveryTime)).atZone(OfferMapper.BISHKEK).toOffsetDateTime();
        }
        MyActivityResponse.Period period = kind.equals("free-publication")
                ? new MyActivityResponse.Period(time(parent, "available_from"), time(parent, "available_until")) : null;
        MyActivityResponse.ReviewTarget review = null;
        if (person != null && "COMPLETED".equals(status)) {
            String reviewType = kind.equals("passenger") ? "passenger" : kind.equals("parcel-request") ? "parcel"
                    : free ? "freeTransportRequest" : type.equals("parcel") ? "parcelOrder"
                    : type.equals("ride") ? "ride" : "cargo";
            UUID reviewId = kind.equals("passenger") || kind.equals("parcel-request") || free ? row.id() : uuid(parent, "id");
            review = new MyActivityResponse.ReviewTarget(reviewType, reviewId, person);
        }
        String publicId = text(kind.equals("passenger") || kind.equals("parcel-request") || kind.equals("free-request")
                ? entry : parent, "public_id");
        return new MyActivityResponse(kind + ":" + row.id(), publicId, type, group, status, statusType,
                row.publication(), row.hasOrder(), new MyActivityResponse.Route(text(parent, "mode"),
                place(parent, "from"), place(parent, "to"), place(parent, "area")),
                price, priceKind, text(parent, "price_unit"), description, text(parent, "weight_kg"),
                date, departureAt, period, person, vehicle(row),
                row.publication() && !kind.equals("trip-publication") ? row.pending() : 0,
                kind.equals("trip-publication") || kind.equals("free-pending") ? row.pending() : 0,
                row.confirmed(), targetType, uuid(parent, "id"), action, review,
                kind.equals("trip-publication") && "COMPLETED".equals(status) ? row.id() : null,
                dimensions(kind.equals("parcel-request") || kind.equals("free-request") ? entry : parent),
                kind.equals("trip-publication") && parent.path("offered_seats").asInt(0) > 0
                        && parent.path("allows_parcels").asBoolean(false),
                kind.equals("trip-publication") ? text(parent, "parcel_price") : null);
    }

    private static String dimensions(JsonNode data) {
        String length = text(data, "length_cm"), width = text(data, "width_cm"), height = text(data, "height_cm");
        if (length != null && width != null && height != null)
            return sizePart(length, 0) + " × " + sizePart(width, 0) + " × " + sizePart(height, 0) + " см";
        length = text(data, "length_m"); width = text(data, "width_m"); height = text(data, "height_m");
        if (length != null && width != null && height != null)
            return sizePart(length, 2) + " × " + sizePart(width, 2) + " × " + sizePart(height, 2) + " см";
        return text(data, "dimensions");
    }
    private static String sizePart(String value, int shift) {
        return new BigDecimal(value).movePointRight(shift).stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String activityType(String kind, JsonNode parent) {
        if (kind.startsWith("cargo")) return "ANIMALS".equals(text(parent, "request_type")) ? "animals" : "cargo";
        if (kind.startsWith("ride")) return "ride";
        if (kind.startsWith("free-")) return "free-transport";
        if (kind.startsWith("parcel")) return "parcel";
        return "trip";
    }

    private static String statusType(String kind, String type) {
        return switch (kind) {
            case "passenger" -> "passenger";
            case "parcel-request" -> "parcel";
            case "free-request", "free-pending" -> "freeTransportRequest";
            case "free-publication" -> "freeTransport";
            case "parcel-offer" -> "parcelOffer";
            case "cargo-offer", "ride-offer" -> "offer";
            case "parcel-publication" -> "parcelOrder";
            case "cargo-publication" -> "cargo";
            default -> type;
        };
    }

    private static String action(String kind, String group) {
        if (!"attention".equals(group)) return "OPEN";
        return switch (kind) {
            case "trip-publication", "free-pending" -> "REVIEW_REQUESTS";
            case "parcel-request" -> "REVIEW_PRICE";
            default -> "CHOOSE_CARRIER";
        };
    }

    private static PublicVehicleResponse vehicle(Row row) {
        JsonNode data = text(row.entry(), "agreed_vehicle_id") != null ? row.entry()
                : text(row.parent(), "agreed_vehicle_id") != null ? row.parent() : row.vehicle();
        if (data.isNull()) return null;
        String prefix = text(data, "agreed_vehicle_id") == null ? "" : "agreed_vehicle_";
        String type = text(data, prefix.isEmpty() ? "vehicle_type" : prefix + "type");
        String bodyType = text(data, prefix + "body_type");
        String load = text(data, prefix + "load_capacity_kg");
        return new PublicVehicleResponse(uuid(data, prefix + "id"), type,
                text(data, prefix + "brand"), text(data, prefix + "model"), text(data, prefix + "color"),
                data.path(prefix + "passenger_capacity").asInt(), load == null ? null : new BigDecimal(load),
                bodyType == null ? null : BodyType.valueOf(bodyType),
                data.path(prefix.isEmpty() ? "supports_animal_transport" : prefix + "supports_animals").asBoolean());
    }

    private static LocationResponse place(JsonNode data, String prefix) {
        String label = text(data, prefix + "_label");
        return label == null ? null : new LocationResponse(label, data.path(prefix + "_latitude").asDouble(),
                data.path(prefix + "_longitude").asDouble(), text(data, prefix + "_locality_key"), text(data, prefix + "_locality_name"));
    }

    private static String text(JsonNode data, String key) {
        JsonNode value = data.path(key);
        return value.isMissingNode() || value.isNull() ? null : value.asString();
    }

    private static UUID uuid(JsonNode data, String key) {
        String value = text(data, key);
        return value == null ? null : UUID.fromString(value);
    }

    private static OffsetDateTime time(JsonNode data, String key) {
        String value = text(data, key);
        return value == null ? null : OfferMapper.toBishkek(OffsetDateTime.parse(value));
    }

    private static LocalDate date(String value) {
        return value == null ? null : LocalDate.parse(value);
    }
}
