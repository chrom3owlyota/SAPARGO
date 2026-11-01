package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.PublicUserResponse;
import kg.attractor.sapargo.dto.PublicUserVehicleResponse;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.service.VehicleService;
import kg.attractor.sapargo.service.TransportStatisticsService;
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
    private final VehicleService vehicles;
    private final TransportStatisticsService statistics;
    private final ReviewService reviewService;

    public ProfileServiceImpl(UserService userService, VehicleService vehicles,
                              TransportStatisticsService statistics, ReviewService reviewService) {
        this.userService = userService;
        this.vehicles = vehicles;
        this.statistics = statistics;
        this.reviewService = reviewService;
    }

    @Override
    public PublicUserResponse getPublicProfile(UUID userId) {
        User user = userService.findById(userId);
        PublicUserVehicleResponse vehicle = vehicles.findOptionalByOwnerId(userId)
                .map(value -> new PublicUserVehicleResponse(value.getId(), value.getType(), value.getBrand()))
                .orElse(null);
        var rating = reviewService.ratings(List.of(userId)).get(0);
        return new PublicUserResponse(user.getId(), user.getName(), toBishkek(user.getCreatedAt()), vehicle,
                statistics.completedBy(userId), rating.average(), rating.count());
    }
}
