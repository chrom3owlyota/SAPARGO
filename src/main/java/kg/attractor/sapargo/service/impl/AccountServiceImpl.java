package kg.attractor.sapargo.service.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.validation.PhoneNumbers;
import kg.attractor.sapargo.validation.AccountRules;
import kg.attractor.sapargo.repository.PasswordResetTokenRepository;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.AccountService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.VehicleService;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AccountServiceImpl implements AccountService {
    private final UserService userService;
    private final VehicleService vehicleService;
    private final SecurityContextRepository securityContextRepository;
    private final TransactionTemplate transactionTemplate;
    private final RestrictionService restrictionService;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetTokenRepository passwordResetTokens;

    public AccountServiceImpl(
            UserService userService,
            VehicleService vehicleService,
            SecurityContextRepository securityContextRepository,
            TransactionTemplate transactionTemplate,
            RestrictionService restrictionService,
            PasswordEncoder passwordEncoder,
            PasswordResetTokenRepository passwordResetTokens) {

        this.userService = userService;
        this.vehicleService = vehicleService;
        this.securityContextRepository = securityContextRepository;
        this.transactionTemplate = transactionTemplate;
        this.restrictionService = restrictionService;
        this.passwordEncoder = passwordEncoder;
        this.passwordResetTokens = passwordResetTokens;
    }

    @Override
    public AccountResponse getCurrentAccount() {
        return toResponse(userService.getCurrentUser());
    }

    @Override
    @Transactional
    public AccountResponse updatePhone(PhoneUpdateRequest request) {
        User user = userService.getCurrentUser();
        user.setPhone(PhoneNumbers.normalize(request.phoneCountry(), request.phone(), false));
        return toResponse(userService.save(user));
    }

    @Override
    @Transactional
    public AccountResponse updateLanguage(LanguageUpdateRequest request) {
        User user = userService.getCurrentUser();
        user.setLanguage(Language.valueOf(request.language().toUpperCase(Locale.ROOT)));
        return toResponse(userService.save(user));
    }

    @Override
    @Transactional
    public AccountResponse updateName(NameUpdateRequest request) {
        AccountRules.validateName(request.name());
        User user = userService.getCurrentUser();
        user.setName(request.name());
        return toResponse(userService.save(user));
    }

    @Override
    @Transactional
    public int changePassword(PasswordChangeRequest request) {
        AccountRules.validatePassword(request.password(), request.passwordConfirmation());
        User user = userService.getCurrentUserForUpdate();
        if (request.currentPassword().getBytes(StandardCharsets.UTF_8).length > AccountRules.PASSWORD_MAX_UTF8_BYTES
                || !passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    Map.of("currentPassword", "incorrect_password"));
        }
        if (request.currentPassword().equals(request.password())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    Map.of("password", "password_unchanged"));
        }
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setSessionVersion(user.getSessionVersion() + 1);
        userService.save(user);
        passwordResetTokens.invalidateActive(user.getId(), OffsetDateTime.now());
        return user.getSessionVersion();
    }

    @Override
    @Transactional
    public VehicleResponse updateVehicle(VehicleRequest request) {
        User user = userService.getCurrentUser();
        return toVehicleResponse(vehicleService.update(user, request));
    }

    @Override
    public VehicleResponse getCurrentVehicle() {
        User user = userService.getCurrentUser();
        return toVehicleResponse(vehicleService.findByOwnerId(user.getId()));
    }

    @Override
    public VehicleResponse addVehicle(
            VehicleRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        VehicleCreationResult result = transactionTemplate.execute(status -> {
            User user = userService.getCurrentUser();

            if (user.getPhone() == null || user.getPhone().isBlank()) {
                throw new ApiException(HttpStatus.CONFLICT, "phone_required");
            }

            Vehicle vehicle = vehicleService.create(user, request, "");

            userService.addRole(user, RoleName.DRIVER);
            user = userService.save(user);

            List<SimpleGrantedAuthority> authorities = user.getRoles().stream()
                    .map(role -> new SimpleGrantedAuthority(
                            "ROLE_" + role.getRoleName().name()))
                    .toList();

            return new VehicleCreationResult(vehicle, authorities);
        });

        if (result == null) {
            throw new ApiException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "internal_error");
        }

        refreshAuthentication(
                result.authorities(), httpRequest, httpResponse);

        return toVehicleResponse(result.vehicle());
    }

    private void refreshAuthentication(
            List<SimpleGrantedAuthority> authorities,
            HttpServletRequest request,
            HttpServletResponse response) {

        Authentication current =
                SecurityContextHolder.getContext().getAuthentication();

        if (current == null || !current.isAuthenticated()) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "authentication_required");
        }

        Authentication updated =
                UsernamePasswordAuthenticationToken.authenticated(
                        current.getName(), null, authorities);

        SecurityContext context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(updated);
        SecurityContextHolder.setContext(context);

        securityContextRepository.saveContext(context, request, response);
    }

    private record VehicleCreationResult(
            Vehicle vehicle,
            List<SimpleGrantedAuthority> authorities) {
    }

    private AccountResponse toResponse(User user) {
        VehicleResponse vehicle = null;
        VehicleRestrictionResponse vehicleRestriction = null;
        if (vehicleService.existsByOwnerId(user.getId())) {
            Vehicle owned = vehicleService.findByOwnerId(user.getId());
            vehicle = toVehicleResponse(owned);
            if (owned.isRestricted()) {
                vehicleRestriction = new VehicleRestrictionResponse(owned.getRestrictionReason(),
                        OfferMapper.toBishkek(owned.getRestrictedAt()));
            }
        }
        return new AccountResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getRoles().stream().map(role -> role.getRoleName()).toList(),
                user.getLanguage().name().toLowerCase(Locale.ROOT),
                vehicle,
                restrictionService.current(user.getId()),
                vehicleRestriction
        );
    }

    private VehicleResponse toVehicleResponse(Vehicle vehicle) {
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getType(),
                vehicle.getBrand(),
                vehicle.getModel(),
                vehicle.getLicensePlate(),
                vehicle.getColor(),
                vehicle.getPassengerCapacity(),
                vehicle.getLoadCapacityKg(),
                vehicle.getBodyType(),
                vehicle.isSupportsAnimalTransport()
        );
    }
}
