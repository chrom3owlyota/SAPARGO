package kg.attractor.sapargo.service.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kg.attractor.sapargo.dto.AccountResponse;
import kg.attractor.sapargo.dto.RegisterRequest;
import kg.attractor.sapargo.validation.PhoneNumbers;
import kg.attractor.sapargo.dto.VehicleResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.AuthService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.VehicleService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AuthServiceImpl implements AuthService {
    private final UserService userService;
    private final VehicleService vehicleService;
    private final PasswordEncoder passwordEncoder;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;
    private final TransactionTemplate transactionTemplate;

    public AuthServiceImpl(
            UserService userService,
            VehicleService vehicleService,
            PasswordEncoder passwordEncoder,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            SecurityContextRepository securityContextRepository,
            TransactionTemplate transactionTemplate) {
        this.userService = userService;
        this.vehicleService = vehicleService;
        this.passwordEncoder = passwordEncoder;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextRepository = securityContextRepository;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public AccountResponse register(RegisterRequest request, HttpServletRequest httpRequest,
                                    HttpServletResponse httpResponse) {
        validateRegistration(request);

        RegistrationResult result;
        try {
            result = transactionTemplate.execute(status -> createRegistration(request));
        } catch (RuntimeException exception) {
            if (isEmailIntegrityConflict(exception) && userService.existsByEmail(request.email())) {
                throw emailTaken();
            }
            throw exception;
        }

        if (result == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error");
        }

        authenticateAfterRegistration(result.user(), httpRequest, httpResponse);
        return toResponse(result.user(), result.vehicle());
    }

    private RegistrationResult createRegistration(RegisterRequest request) {
        Language language = request.language() == null
                ? Language.RU
                : Language.valueOf(request.language().toUpperCase(Locale.ROOT));

        User user = userService.create(
                request.name(),
                request.email(),
                passwordEncoder.encode(request.password()),
                PhoneNumbers.normalize(request.phoneCountry(), request.phone(), true),
                language,
                RoleName.CLIENT
        );

        Vehicle vehicle = null;
        if (request.vehicle() != null) {
            vehicle = vehicleService.create(user, request.vehicle(), "vehicle.");
            userService.addRole(user, RoleName.DRIVER);
            user = userService.save(user);
        }

        return new RegistrationResult(user, vehicle);
    }

    private void validateRegistration(RegisterRequest request) {
        if (!request.password().equals(request.passwordConfirmation())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "password_mismatch",
                    Map.of("passwordConfirmation", "password_mismatch"));
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    Map.of("password", "invalid_length"));
        }
        if (userService.existsByEmail(request.email())) {
            throw emailTaken();
        }
        if (request.vehicle() != null && (request.phone() == null || request.phone().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    Map.of("phone", "required"));
        }
    }

    private boolean isEmailIntegrityConflict(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof DataIntegrityViolationException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "email_taken",
                Map.of("email", "email_taken"));
    }

    private void authenticateAfterRegistration(User user, HttpServletRequest request,
                                               HttpServletResponse response) {
        List<SimpleGrantedAuthority> authorities = authorities(user);
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                user.getEmail(), null, authorities);

        request.getSession(true);
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response);

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

    private AccountResponse toResponse(User user, Vehicle vehicle) {
        VehicleResponse vehicleResponse = vehicle == null ? null : new VehicleResponse(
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

        return new AccountResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getRoles().stream().map(role -> role.getRoleName()).toList(),
                user.getLanguage().name().toLowerCase(Locale.ROOT),
                vehicleResponse,
                null
        );
    }

    private List<SimpleGrantedAuthority> authorities(User user) {
        return user.getRoles().stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role.getRoleName().name()))
                .toList();
    }

    private record RegistrationResult(User user, Vehicle vehicle) {}
}
