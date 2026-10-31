package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.ReviewService;
import kg.attractor.sapargo.service.UserService;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.hibernate.exception.ConstraintViolationException;
import java.util.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
@Transactional(readOnly = true)
public class ReviewServiceImpl implements ReviewService {
    private final ReviewRepository reviews;
    private final PassengerRequestRepository passengers;
    private final ParcelRequestRepository parcels;
    private final CargoRequestRepository cargo;
    private final CargoOfferRepository offers;
    private final FreeTransportRequestRepository freeTransportRequests;
    private final ParcelOrderRepository parcelOrders;
    private final ParcelOfferRepository parcelOffers;
    private final RideRequestRepository rideRequests;
    private final RideOfferRepository rideOffers;
    private final UserRepository users;
    private final UserService currentUsers;


    public ReviewServiceImpl(
            ReviewRepository reviews,
            PassengerRequestRepository passengers,
            ParcelRequestRepository parcels,
            CargoRequestRepository cargo,
            CargoOfferRepository offers,
            FreeTransportRequestRepository freeTransportRequests,
            ParcelOrderRepository parcelOrders,
            ParcelOfferRepository parcelOffers,
            RideRequestRepository rideRequests,
            RideOfferRepository rideOffers,
            UserRepository users,
            UserService currentUsers) {
        this.reviews = reviews;
        this.passengers = passengers;
        this.parcels = parcels;
        this.cargo = cargo;
        this.offers = offers;
        this.freeTransportRequests = freeTransportRequests;
        this.parcelOrders = parcelOrders;
        this.parcelOffers = parcelOffers;
        this.rideRequests = rideRequests;
        this.rideOffers = rideOffers;
        this.users = users;
        this.currentUsers = currentUsers;
    }


    @Override
    @Transactional
    public ReviewResponse create(ReviewType type, UUID id, ReviewCreateRequest request) {
        User author = currentUsers.getCurrentUser();
        Target target = target(type, id, author);
        if (target.recipient() == null || !target.completed()) throw conflict("invalid_state");
        if (author.getId().equals(target.recipient().getId()))
            throw new ApiException(HttpStatus.FORBIDDEN, "self_review");
        if (mine(type, id, author.getId()).isPresent()) throw conflict("review_exists");
        Review review = new Review();
        review.setAuthor(author);
        review.setRecipient(target.recipient());
        review.setPassengerRequest(target.passenger());
        review.setParcelRequest(target.parcel());
        review.setCargoRequest(target.cargo());
        review.setFreeTransportRequest(target.freeTransportRequest());
        review.setParcelOrder(target.parcelOrder());
        review.setRideRequest(target.rideRequest());
        review.setRating(request.rating().shortValueExact());
        review.setText(trimToNull(request.text()));
        try {
            return response(reviews.saveAndFlush(review));
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                String constraint = null;
                if (cause instanceof ConstraintViolationException violation) {
                    constraint = violation.getConstraintName();
                } else if (cause instanceof PSQLException postgres && "23505".equals(postgres.getSQLState())
                        && postgres.getServerErrorMessage() != null) {
                    constraint = postgres.getServerErrorMessage().getConstraint();
                }

                if (constraint != null && Set.of(
                        "uq_reviews_passenger",
                        "uq_reviews_parcel",
                        "uq_reviews_cargo",
                        "uq_reviews_free_transport",
                        "uq_reviews_parcel_order",
                        "uq_reviews_ride"
                ).contains(constraint)) {
                    throw conflict("review_exists");
                }

            }
            throw exception;
        }
    }

    @Override
    public ReviewStateResponse state(ReviewType type, UUID id) {
        User author = currentUsers.getCurrentUser();
        Target target = target(type, id, author);
        ReviewResponse existing = mine(type, id, author.getId()).map(ReviewServiceImpl::response).orElse(null);
        return state(author, target.recipient(), target.completed(), existing);
    }

    private static ReviewStateResponse state(User author, User recipient, boolean completed, ReviewResponse existing) {
        boolean canReview = completed && recipient != null
                && !recipient.getId().equals(author.getId()) && existing == null;
        return new ReviewStateResponse(canReview,
                recipient == null ? null : toSummary(recipient), existing);
    }

    @Override
    public Map<UUID, ReviewStateResponse> passengerStates(List<PassengerRequest> requests, User viewer) {
        if (requests.isEmpty()) return Map.of();
        Map<UUID, ReviewResponse> own = new HashMap<>();
        reviews.findByAuthor_IdAndPassengerRequest_IdIn(viewer.getId(), requests.stream().map(PassengerRequest::getId).toList())
                .forEach(review -> own.put(review.getPassengerRequest().getId(), response(review)));
        Map<UUID, ReviewStateResponse> result = new HashMap<>();
        for (PassengerRequest request : requests) {
            User recipient = counterpart(viewer, request.getPassenger(), request.getTrip().getDriver());
            result.put(request.getId(), state(viewer, recipient,
                    request.getStatus() == PassengerRequestStatus.COMPLETED, own.get(request.getId())));
        }
        return result;
    }

    @Override
    public Map<UUID, ReviewStateResponse> parcelStates(List<ParcelRequest> requests, User viewer) {
        if (requests.isEmpty()) return Map.of();
        Map<UUID, ReviewResponse> own = new HashMap<>();
        reviews.findByAuthor_IdAndParcelRequest_IdIn(viewer.getId(), requests.stream().map(ParcelRequest::getId).toList())
                .forEach(review -> own.put(review.getParcelRequest().getId(), response(review)));
        Map<UUID, ReviewStateResponse> result = new HashMap<>();
        for (ParcelRequest request : requests) {
            User recipient = counterpart(viewer, request.getSender(), request.getTrip().getDriver());
            result.put(request.getId(), state(viewer, recipient,
                    request.getStatus() == ParcelRequestStatus.COMPLETED, own.get(request.getId())));
        }
        return result;
    }

    @Override
    public Map<UUID, ReviewStateResponse> offerStates(List<CargoOffer> cargoOffers, User viewer) {
        if (cargoOffers.isEmpty()) return Map.of();
        List<UUID> ids = cargoOffers.stream().filter(offer -> offer.getStatus() == CargoOfferStatus.ACCEPTED)
                .map(offer -> offer.getCargoRequest().getId()).distinct().toList();
        Map<UUID, ReviewResponse> own = new HashMap<>();
        if (!ids.isEmpty()) {
            reviews.findByAuthor_IdAndCargoRequest_IdIn(viewer.getId(), ids)
                    .forEach(review -> own.put(review.getCargoRequest().getId(), response(review)));
        }
        Map<UUID, ReviewStateResponse> result = new HashMap<>();
        for (CargoOffer offer : cargoOffers) {
            User recipient = counterpart(viewer, offer.getCargoRequest().getClient(), offer.getVehicle().getOwner());
            boolean selected = offer.getStatus() == CargoOfferStatus.ACCEPTED;
            result.put(offer.getId(), state(viewer, recipient,
                    selected && offer.getCargoRequest().getStatus() == CargoRequestStatus.COMPLETED,
                    selected ? own.get(offer.getCargoRequest().getId()) : null));
        }
        return result;
    }

    @Override
    public ReviewPageResponse received(UUID userId, int page, int size) {
        var pageable = pageRequest(page, size);
        if (!users.existsById(userId)) throw notFound();
        var found = reviews.findReceived(userId, pageable);
        return new ReviewPageResponse(found.map(row -> new ReviewResponse(row.getId(), new UserSummaryResponse(row.getAuthorId(), row.getAuthorName()),
                row.getRating(), row.getText(), toBishkek(row.getCreatedAt()))).getContent(), page, size,
                found.getTotalElements(), totals(List.of(userId)).get(userId));
    }

    @Override
    public List<UserRatingResponse> ratings(List<UUID> userIds) {
        if (userIds == null || userIds.isEmpty() || userIds.size() > 50 || userIds.stream().anyMatch(Objects::isNull))
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        List<UUID> ids = userIds.stream().distinct().toList();
        if (users.countByIdIn(ids) != ids.size()) throw notFound();
        Map<UUID, RatingResponse> totals = totals(ids);
        return ids.stream().map(id -> new UserRatingResponse(id, totals.get(id).average(), totals.get(id).count())).toList();
    }

    private Map<UUID, RatingResponse> totals(List<UUID> ids) {
        Map<UUID, RatingResponse> result = new HashMap<>();
        ids.forEach(id -> result.put(id, new RatingResponse(null, 0)));
        reviews.ratings(ids).forEach(row -> result.put(row.getUserId(), new RatingResponse(BigDecimal.valueOf(row.getPoints())
                .divide(BigDecimal.valueOf(row.getAmount()), 1, RoundingMode.HALF_UP), row.getAmount())));
        return result;
    }


    private Optional<Review> mine(ReviewType type, UUID id, UUID author) {
        return switch (type) {
            case PASSENGER ->
                    reviews.findByAuthor_IdAndPassengerRequest_Id(author, id);
            case PARCEL ->
                    reviews.findByAuthor_IdAndParcelRequest_Id(author, id);
            case CARGO ->
                    reviews.findByAuthor_IdAndCargoRequest_Id(author, id);
            case FREE_TRANSPORT ->
                    reviews.findByAuthor_IdAndFreeTransportRequest_Id(author, id);
            case PARCEL_ORDER ->
                    reviews.findByAuthor_IdAndParcelOrder_Id(author, id);
            case RIDE ->
                    reviews.findByAuthor_IdAndRideRequest_Id(author, id);
        };
    }



    private Target target(ReviewType type, UUID id, User author) {
        return switch (type) {
            case PASSENGER -> {
                PassengerRequest request = passengers.findById(id)
                        .orElseThrow(OfferMapper::notFound);
                User recipient = counterpart(
                        author, request.getPassenger(), request.getTrip().getDriver());
                yield new Target(recipient,
                        request.getStatus() == PassengerRequestStatus.COMPLETED,
                        request, null, null, null, null, null);
            }
            case PARCEL -> {
                ParcelRequest request = parcels.findById(id)
                        .orElseThrow(OfferMapper::notFound);
                User recipient = counterpart(
                        author, request.getSender(), request.getTrip().getDriver());
                yield new Target(recipient,
                        request.getStatus() == ParcelRequestStatus.COMPLETED,
                        null, request, null, null, null, null);
            }
            case CARGO -> {
                CargoRequest request = cargo.findById(id)
                        .orElseThrow(OfferMapper::notFound);
                List<CargoOffer> selected =
                        offers.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.ACCEPTED);
                User driver = selected.size() == 1
                        ? selected.get(0).getVehicle().getOwner() : null;
                User recipient = counterpart(author, request.getClient(), driver);
                yield new Target(recipient,
                        request.getStatus() == CargoRequestStatus.COMPLETED,
                        null, null, request, null, null, null);
            }
            case FREE_TRANSPORT -> {
                FreeTransportRequest request = freeTransportRequests.findById(id)
                        .orElseThrow(OfferMapper::notFound);
                User recipient = counterpart(
                        author, request.getClient(), request.getFreeTransport().getDriver());
                yield new Target(recipient,
                        request.getStatus() == FreeTransportRequestStatus.COMPLETED,
                        null, null, null, request, null, null);
            }
            case PARCEL_ORDER -> {
                ParcelOrder order = parcelOrders.findById(id)
                        .orElseThrow(OfferMapper::notFound);
                List<ParcelOffer> selected =
                        parcelOffers.findByParcelOrder_IdAndStatus(id, ParcelOfferStatus.ACCEPTED);
                User driver = selected.size() == 1
                        ? selected.get(0).getVehicle().getOwner() : null;
                User recipient = counterpart(author, order.getSender(), driver);
                yield new Target(recipient,
                        order.getStatus() == ParcelOrderStatus.COMPLETED,
                        null, null, null, null, order, null);
            }
            case RIDE -> {
                RideRequest request = rideRequests.findById(id)
                        .orElseThrow(OfferMapper::notFound);
                List<RideOffer> selected =
                        rideOffers.findByRideRequestIdAndStatus(id, RideOfferStatus.ACCEPTED);
                User driver = selected.size() == 1
                        ? selected.get(0).getDriver() : null;
                User recipient = counterpart(author, request.getPassenger(), driver);
                yield new Target(recipient,
                        request.getStatus() == RideRequestStatus.COMPLETED,
                        null, null, null, null, null, request);
            }
        };
    }


    private static User counterpart(User author, User client, User driver) {
        if (author.getId().equals(client.getId())) return driver;
        if (driver != null && author.getId().equals(driver.getId())) return client;
        throw forbidden();
    }

    private static ReviewResponse response(Review review) {
        return new ReviewResponse(review.getId(), toSummary(review.getAuthor()), review.getRating(),
                review.getText(), toBishkek(review.getCreatedAt()));
    }


    private record Target(
            User recipient,
            boolean completed,
            PassengerRequest passenger,
            ParcelRequest parcel,
            CargoRequest cargo,
            FreeTransportRequest freeTransportRequest,
            ParcelOrder parcelOrder,
            RideRequest rideRequest
    ) {}

}
