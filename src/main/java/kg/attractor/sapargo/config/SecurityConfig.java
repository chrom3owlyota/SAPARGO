package kg.attractor.sapargo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;

@Configuration
public class SecurityConfig {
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
            SecurityContextRepository securityContextRepository) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/auth.html", "/create.html",
                        "/details.html", "/profile.html", "/user.html", "/map-demo.html",
                        "/login.html", "/register.html", "/forgot-password.html", "/reset-password.html",
                        "/notifications.html", "/favorites.html", "/animals.html",
                        "/css/**", "/js/**", "/images/**", "/vendor/**",
                        "/i18n/**", "/favicon.ico",
                        "/assets/*/css/**", "/assets/*/js/**", "/assets/*/vendor/**",
                        "/assets/*/images/**", "/assets/*/i18n/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/admin.html").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/csrf", "/api/trips", "/api/trips/{id}",
                        "/api/cargo-requests", "/api/cargo-requests/{id}",
                        "/api/parcel-orders", "/api/parcel-orders/{id}",
                        "/api/ride-requests", "/api/ride-requests/{id}",
                        "/api/free-transports", "/api/free-transports/{id}",
                        "/api/maps/**",
                        "/api/users/{id}", "/api/users/{id}/reviews", "/api/users/{id}/free-transports",
                        "/api/reviews/ratings",
                        "/api/directions/popular").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll());

        http.securityContext(context -> context.securityContextRepository(securityContextRepository));
        http.exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, exception) ->
                        errors.write(response, 401, "authentication_required"))
                .accessDeniedHandler((request, response, exception) ->
                        errors.write(response, 403,
                                exception instanceof CsrfException ? "csrf_invalid" : "forbidden")));

        http.requestCache(cache -> cache.disable());

        http.formLogin(form -> form
                .loginPage("/login.html")
                .loginProcessingUrl("/api/auth/login")
                .usernameParameter("email")
                .passwordParameter("password")
                .securityContextRepository(securityContextRepository)
                .successHandler((request, response, authentication) -> response.setStatus(204))
                .failureHandler((request, response, exception) ->
                        errors.write(response, 401, "invalid_credentials")));

        http.logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));

        return http.build();
    }
}
