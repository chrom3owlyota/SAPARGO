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
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityErrorWriter errors)
            throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/auth.html", "/create.html",
                        "/details.html", "/css/**", "/js/**", "/images/**", "/vendor/**",
                        "/i18n/**", "/favicon.ico").permitAll()
                .requestMatchers(
                        HttpMethod.GET,
                        "/api/trips/my",
                        "/api/cargo-requests/my"
                ).authenticated()
                .requestMatchers(
                        HttpMethod.GET,
                        "/api/csrf",
                        "/api/trips",
                        "/api/trips/{id}",
                        "/api/cargo-requests",
                        "/api/cargo-requests/search",
                        "/api/cargo-requests/{id}",
                        "/api/maps/**"
                ).permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll());

        // Session CSRF protection stays enabled, including login and registration.
        http.exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, exception) ->
                        errors.write(response, 401, "authentication_required"))
                .accessDeniedHandler((request, response, exception) ->
                        errors.write(response, 403,
                                exception instanceof CsrfException ? "csrf_invalid" : "forbidden")));
        http.requestCache(cache -> cache.disable());
        http.formLogin(form -> form
                .loginPage("/auth.html")
                .loginProcessingUrl("/api/auth/login")
                .usernameParameter("email")
                .passwordParameter("password")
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
