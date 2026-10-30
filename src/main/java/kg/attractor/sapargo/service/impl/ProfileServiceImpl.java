package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.PublicUserResponse;
import kg.attractor.sapargo.dto.PublicUserVehicleResponse;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.repository.CargoOfferRepository;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.ProfileService;
import kg.attractor.sapargo.service.ReviewService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.List;

import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;

@Service
@Transactional(readOnly = true)
public class ProfileServiceImpl implements ProfileService {
    private final UserService userService;
    private final VehicleRepository vehicleRepository;
    private final TripRepository tripRepository;
    private final CargoRequestRepository cargoRequestRepository;
    private final CargoOfferRepository cargoOfferRepository;
    private final ReviewService reviewService;

    public ProfileServiceImpl(UserService userService, VehicleRepository vehicleRepository,
                              TripRepository tripRepository, CargoRequestRepository cargoRequestRepository,
                              CargoOfferRepository cargoOfferRepository, ReviewService reviewService) {
        this.userService = userService;
        this.vehicleRepository = vehicleRepository;
        this.tripRepository = tripRepository;
        this.cargoRequestRepository = cargoRequestRepository;
        this.cargoOfferRepository = cargoOfferRepository;
        this.reviewService = reviewService;
    }

    @Override
    public PublicUserResponse getPublicProfile(UUID userId) {
        User user = userService.findById(userId);
        PublicUserVehicleResponse vehicle = vehicleRepository.findByOwner_Id(userId)
                .map(value -> new PublicUserVehicleResponse(value.getId(), value.getType(), value.getBrand()))
                .orElse(null);
        var rating = reviewService.ratings(List.of(userId)).get(0);
        return new PublicUserResponse(user.getId(), user.getName(), toBishkek(user.getCreatedAt()), vehicle,
                countCompletedTransports(userId), rating.average(), rating.count());
    }

    private long countCompletedTransports(UUID userId) {
        return tripRepository.countByDriver_IdAndStatus(userId, TripStatus.COMPLETED)
                + cargoOfferRepository.countCompletedAsDriver(userId, CargoOfferStatus.ACCEPTED,
                CargoRequestStatus.COMPLETED)
                + cargoRequestRepository.countByClient_IdAndStatus(userId, CargoRequestStatus.COMPLETED);
    }
}
