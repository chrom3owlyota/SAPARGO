package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminUserResponse;
import kg.attractor.sapargo.dto.AdminUserSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.VehicleResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.service.VehicleService;
import kg.attractor.sapargo.service.AdminUserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;
import static kg.attractor.sapargo.service.impl.OfferMapper.trimToNull;

@Service
@Transactional(readOnly = true)
public class AdminUserServiceImpl implements AdminUserService {
    static final int MAX_QUERY_LENGTH = 100;

    private final UserRepository users;
    private final VehicleService vehicles;

    public AdminUserServiceImpl(UserRepository users, VehicleService vehicles) {
        this.users = users;
        this.vehicles = vehicles;
    }

    @Override
    public PageResponse<AdminUserSummaryResponse> search(String query, RoleName role, int page, int size) {
        Pageable pageable = pageRequest(page, size);
        String text = trimToNull(query);
        if (text != null && text.length() > MAX_QUERY_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        Page<User> result;
        if (text == null && role == null) {
            result = users.findAll(pageable);
        } else {
            String digits = text != null && text.matches("[+()0-9\\s-]+")
                    ? text.replaceAll("[^0-9]", "")
                    : "";
            String phone = digits.isEmpty() ? "" : "%" + digits + "%";
            result = users.searchForAdmin(text == null ? "%" : "%" + escape(text.toLowerCase(Locale.ROOT)) + "%", phone,
                    role == null ? "" : role.name(),
                    PageRequest.of(page, size));
        }
        return toPage(result, this::summary);
    }

    @Override
    public AdminUserResponse findById(UUID id) {
        User user = users.findById(id).orElseThrow(OfferMapper::notFound);
        VehicleResponse vehicle = vehicles.findOptionalByOwnerId(user.getId()).map(AdminUserServiceImpl::vehicle).orElse(null);
        return new AdminUserResponse(user.getId(), user.getName(), user.getEmail(), user.getPhone(), roles(user),
                user.getLanguage().name().toLowerCase(Locale.ROOT),
                toBishkek(user.getCreatedAt()), toBishkek(user.getUpdatedAt()), vehicle);
    }

    private AdminUserSummaryResponse summary(User user) {
        return new AdminUserSummaryResponse(user.getId(), user.getName(), user.getEmail(), user.getPhone(),
                roles(user), vehicles.existsByOwnerId(user.getId()), toBishkek(user.getCreatedAt()));
    }

    private static List<RoleName> roles(User user) {
        return user.getRoles().stream().map(Role::getRoleName).sorted(Comparator.naturalOrder()).toList();
    }

    private static VehicleResponse vehicle(Vehicle vehicle) {
        return new VehicleResponse(vehicle.getId(), vehicle.getType(), vehicle.getBrand(), vehicle.getModel(),
                vehicle.getLicensePlate(), vehicle.getColor(), vehicle.getPassengerCapacity(),
                vehicle.getLoadCapacityKg(), vehicle.getBodyType(), vehicle.isSupportsAnimalTransport());
    }

    private static String escape(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
