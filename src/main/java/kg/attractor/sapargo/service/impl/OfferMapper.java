package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CargoOfferResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelRequestResponse;
import kg.attractor.sapargo.dto.PublicVehicleResponse;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.dto.ReviewStateResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.ParcelRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.function.Function;

final class OfferMapper {
    static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final int MAX_PAGE_SIZE = 50;

    private OfferMapper() {
    }

    static ParcelRequestResponse toResponse(ParcelRequest parcel, ReviewStateResponse review) {
        return new ParcelRequestResponse(
                parcel.getId(),
                parcel.getTrip().getId(),
                toSummary(parcel.getSender()),
                parcel.getDescription(),
                parcel.getPrice(),
                parcel.getStatus(),
                toBishkek(parcel.getCreatedAt()),
                toBishkek(parcel.getUpdatedAt()), review.canReview(), review.myReview());
    }

    static CargoOfferResponse toResponse(CargoOffer offer, ReviewStateResponse review) {
        return new CargoOfferResponse(
                offer.getId(),
                offer.getCargoRequest().getId(),
                toSummary(offer.getVehicle().getOwner()),
                toPublicVehicle(offer.getVehicle()),
                offer.getPrice(),
                offer.getComment(),
                offer.getStatus(),
                toBishkek(offer.getCreatedAt()),
                toBishkek(offer.getUpdatedAt()), review.canReview(), review.myReview());
    }

    static UserSummaryResponse toSummary(User user) {
        return new UserSummaryResponse(user.getId(), user.getName());
    }

    static PublicVehicleResponse toPublicVehicle(Vehicle vehicle) {
        return new PublicVehicleResponse(
                vehicle.getId(),
                vehicle.getType(),
                vehicle.getBrand(),
                vehicle.getModel(),
                vehicle.getColor(),
                vehicle.getPassengerCapacity(),
                vehicle.getLoadCapacityKg(),
                vehicle.getBodyType(),
                vehicle.isSupportsAnimalTransport());
    }

    static TransportContactsResponse toContacts(User client, User driver, Vehicle vehicle) {
        return new TransportContactsResponse(
                new TransportContactsResponse.Contact(client.getId(), client.getName(), client.getPhone()),
                new TransportContactsResponse.Contact(driver.getId(), driver.getName(), driver.getPhone()),
                vehicle.getLicensePlate());
    }

    static OffsetDateTime toBishkek(OffsetDateTime time) {
        return time == null ? null : time.atZoneSameInstant(BISHKEK).toOffsetDateTime();
    }

    static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    static String trimToNull(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return text.trim();
    }

    static Pageable pageRequest(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    }

    static <E, R> PageResponse<R> toPage(Page<E> page, Function<E, R> mapper) {
        return new PageResponse<>(
                page.getContent().stream().map(mapper).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements());
    }

    static boolean hasPhone(User user) {
        return user.getPhone() != null && !user.getPhone().isBlank();
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "not_found");
    }

    static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "forbidden");
    }

    static ApiException conflict(String code) {
        return new ApiException(HttpStatus.CONFLICT, code);
    }
}
