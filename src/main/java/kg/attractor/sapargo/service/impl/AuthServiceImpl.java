package kg.attractor.sapargo.service.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kg.attractor.sapargo.dto.AccountResponse;
import kg.attractor.sapargo.dto.RegisterRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.AuthService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.VehicleService;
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

import java.util.List;

@Service
public class AuthServiceImpl implements AuthService {
    private final UserService userService;
    private final VehicleService vehicleService;
    private final PasswordEncoder passwordEncoder;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;

    public AuthServiceImpl(
            UserService userService,
            VehicleService vehicleService,
            PasswordEncoder passwordEncoder,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            SecurityContextRepository securityContextRepository) {
        this.userService = userService;
        this.vehicleService = vehicleService;
        this.passwordEncoder = passwordEncoder;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextRepository = securityContextRepository;
    }

    @Override
    @Transactional
    public AccountResponse register(RegisterRequest request, HttpServletRequest httpRequest,
                                    HttpServletResponse httpResponse) {
        if (!request.password().equals(request.passwordConfirmation())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "password_mismatch",
                    java.util.Map.of("passwordConfirmation", "password_mismatch"));
        }
        if (request.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    java.util.Map.of("password", "invalid_length"));
        }
        if (userService.existsByEmail(request.email())) {
            throw new ApiException(HttpStatus.CONFLICT, "email_taken");
        }
        if (request.vehicle() != null && (request.phone() == null || request.phone().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    java.util.Map.of("phone", "required"));
        }

        String language = request.language() == null ? "ru" : request.language();
        User user = userService.create(
                request.name(),
                request.email(),
                passwordEncoder.encode(request.password()),
                request.phone(),
                language,
                RoleName.CLIENT
        );

        Vehicle vehicle = null;
        if (request.vehicle() != null) {
            vehicle = vehicleService.create(user, request.vehicle());
            userService.addRole(user, RoleName.DRIVER);
            user = userService.save(user);
        }

        authenticateAfterRegistration(user, httpRequest, httpResponse);
        return toResponse(user, vehicle);
    }

    private void authenticateAfterRegistration(User user, HttpServletRequest request,
                                               HttpServletResponse response) {
        List<SimpleGrantedAuthority> authorities = user.getRoles().stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role.getRoleName()))
                .toList();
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
        kg.attractor.sapargo.dto.VehicleResponse vehicleResponse = vehicle == null ? null :
                new kg.attractor.sapargo.dto.VehicleResponse(
                        vehicle.getId(),
                        kg.attractor.sapargo.models.enums.VehicleType.valueOf(vehicle.getType()),
                        vehicle.getBrand(), vehicle.getModel(), vehicle.getLicensePlate(), vehicle.getColor(),
                        vehicle.getPassengerCapacity(), vehicle.getLoadCapacityKg(),
                        vehicle.getBodyType() == null ? null : kg.attractor.sapargo.models.enums.BodyType.valueOf(vehicle.getBodyType())
                );
        return new AccountResponse(
                user.getId(), user.getName(), user.getEmail(), user.getPhone(),
                user.getRoles().stream().map(role -> RoleName.valueOf(role.getRoleName())).toList(),
                user.getLanguage(), vehicleResponse
        );
    }
}
