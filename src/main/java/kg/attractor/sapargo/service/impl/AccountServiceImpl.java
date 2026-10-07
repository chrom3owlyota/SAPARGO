package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.AccountService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.VehicleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountServiceImpl implements AccountService {
    private final UserService userService;
    private final VehicleService vehicleService;

    public AccountServiceImpl(UserService userService, VehicleService vehicleService) {
        this.userService = userService;
        this.vehicleService = vehicleService;
    }

    @Override
    public AccountResponse getCurrentAccount() {
        return toResponse(userService.getCurrentUser());
    }

    @Override
    @Transactional
    public AccountResponse updatePhone(PhoneUpdateRequest request) {
        User user = userService.getCurrentUser();
        user.setPhone(request.phone());
        return toResponse(userService.save(user));
    }

    @Override
    @Transactional
    public AccountResponse updateLanguage(LanguageUpdateRequest request) {
        User user = userService.getCurrentUser();
        user.setLanguage(request.language());
        return toResponse(userService.save(user));
    }

    @Override
    public VehicleResponse getCurrentVehicle() {
        User user = userService.getCurrentUser();
        return toVehicleResponse(vehicleService.findByOwnerId(user.getId()));
    }

    @Override
    @Transactional
    public VehicleResponse addVehicle(VehicleRequest request) {
        User user = userService.getCurrentUser();
        if (user.getPhone() == null || user.getPhone().isBlank()) {
            throw new kg.attractor.sapargo.exception.ApiException(
                    org.springframework.http.HttpStatus.CONFLICT, "phone_required");
        }
        Vehicle vehicle = vehicleService.create(user, request);
        userService.addRole(user, RoleName.DRIVER);
        userService.save(user);
        return toVehicleResponse(vehicle);
    }

    private AccountResponse toResponse(User user) {
        VehicleResponse vehicle = null;
        if (vehicleService.existsByOwnerId(user.getId())) {
            vehicle = toVehicleResponse(vehicleService.findByOwnerId(user.getId()));
        }
        return new AccountResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getRoles().stream().map(role -> RoleName.valueOf(role.getRoleName())).toList(),
                user.getLanguage(),
                vehicle
        );
    }

    private VehicleResponse toVehicleResponse(Vehicle vehicle) {
        return new VehicleResponse(
                vehicle.getId(),
                kg.attractor.sapargo.models.enums.VehicleType.valueOf(vehicle.getType()),
                vehicle.getBrand(),
                vehicle.getModel(),
                vehicle.getLicensePlate(),
                vehicle.getColor(),
                vehicle.getPassengerCapacity(),
                vehicle.getLoadCapacityKg(),
                vehicle.getBodyType() == null ? null : kg.attractor.sapargo.models.enums.BodyType.valueOf(vehicle.getBodyType())
        );
    }
}
