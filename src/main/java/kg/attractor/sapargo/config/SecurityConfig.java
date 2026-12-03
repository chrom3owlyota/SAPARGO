package kg.attractor.sapargo.config;

import jakarta.servlet.http.HttpServletRequest;
import kg.attractor.sapargo.dto.ApiErrorResponse;
import kg.attractor.sapargo.models.UserRestriction;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.security.SessionVersionFilter;
import kg.attractor.sapargo.service.RestrictionService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

@Configuration
public class SecurityConfig {
    private static final String[] ADMIN_PAGES = {"/admin.html", "/admin-user.html"};
    static final String[] PUBLIC_API_GET_PATHS = {
            "/api/csrf", "/api/phone-countries", "/api/license-plates/rules", "/api/auth/rules", "/api/trips", "/api/trips/{id}",
            "/api/cargo-requests", "/api/cargo-requests/{id}",
            "/api/animal-requests", "/api/animal-requests/{id}",
            "/api/parcel-orders", "/api/parcel-orders/{id}",
            "/api/ride-requests", "/api/ride-requests/{id}",
            "/api/free-transports", "/api/free-transports/{id}", "/api/maps/**",
            "/api/users/{id}", "/api/users/{id}/reviews", "/api/users/{id}/free-transports",
            "/api/reviews/ratings", "/api/photos", "/api/photos/**",
            "/api/directions/popular", "/api/catalog", "/api/promotions/active", "/api/promotions/tariffs"
    };
    static final String[] PUBLIC_API_POST_PATHS = {
            "/api/auth/register", "/api/auth/login", "/api/auth/password-reset",
            "/api/auth/password-reset/check", "/api/auth/password-reset/confirm"
    };

    private static boolean isAdminPage(HttpServletRequest request) {
        return Arrays.asList(ADMIN_PAGES).contains(request.getRequestURI());
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public SessionAuthenticationStrategy sessionAuthenticationStrategy() {
        return new ChangeSessionIdAuthenticationStrategy();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityErrorWriter errors,
            SecurityContextRepository securityContextRepository,
            ObjectProvider<UserRepository> userRepository,
            ObjectProvider<RestrictionService> restrictionService) throws Exception {
        UserRepository users = userRepository.getIfAvailable();
        RestrictionService restrictions = restrictionService.getIfAvailable();
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**",
                        "/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/**").permitAll()
                .requestMatchers(HttpMethod.GET, ADMIN_PAGES).hasRole("ADMIN")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/auth.html", "/reset-password.html", "/create.html",
                        "/details.html", "/profile.html", "/user.html", "/map-demo.html",
                        "/login.html", "/register.html", "/forgot-password.html", "/reset-password.html",
                        "/notifications.html", "/complaints.html", "/balance.html", "/favorites.html", "/animals.html","/messages.html",
                        "/assets/react/js/**", "/favicon.ico").permitAll()
                .requestMatchers(HttpMethod.GET, "/admin.html").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/*.html").permitAll()
                .requestMatchers(HttpMethod.GET, PUBLIC_API_GET_PATHS).permitAll()
                .requestMatchers(HttpMethod.POST, PUBLIC_API_POST_PATHS).permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll());

        http.securityContext(context -> context.securityContextRepository(securityContextRepository));
        if (users != null) {
            http.addFilterAfter(new SessionVersionFilter(users), SecurityContextHolderFilter.class);
        }
        http.exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, exception) -> {
                    if (isAdminPage(request)) {
                        String next = request.getRequestURI()
                                + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
                        response.sendRedirect("/auth.html?mode=login&next="
                                + URLEncoder.encode(next, StandardCharsets.UTF_8));
                        return;
                    }
                    errors.write(response, 401, "authentication_required");
                })
                .accessDeniedHandler((request, response, exception) -> {
                    if (isAdminPage(request) && !(exception instanceof CsrfException)) {
                        response.sendRedirect("/");
                        return;
                    }
                    errors.write(response, 403,
                            exception instanceof CsrfException ? "csrf_invalid" : "forbidden");
                }));

        http.requestCache(cache -> cache.disable());

        http.formLogin(form -> form
                .loginPage("/login.html")
                .loginProcessingUrl("/api/auth/login")
                .usernameParameter("email")
                .passwordParameter("password")
                .securityContextRepository(securityContextRepository)
                .successHandler((request, response, authentication) -> {
                    if (users != null && restrictions != null) {
                        Optional<UserRestriction> block = users.findByEmailIgnoreCase(authentication.getName())
                                .flatMap(user -> restrictions.activeLogin(user.getId()));
                        if (block.isPresent()) {
                            request.getSession().invalidate();
                            SecurityContextHolder.clearContext();
                            errors.write(response, new ApiErrorResponse(403, "account_blocked", Map.of(),
                                    restrictions.toResponse(block.get())));
                            return;
                        }
                    }
                    if (users != null) {
                        users.findSessionVersionByEmail(authentication.getName()).ifPresent(version ->
                                request.getSession().setAttribute(SessionVersionFilter.SESSION_VERSION, version));
                    }
                    response.setStatus(204);
                })
                .failureHandler((request, response, exception) ->
                        errors.write(response, 401, "invalid_credentials")));

        http.logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));

        return http.build();
    }
}
