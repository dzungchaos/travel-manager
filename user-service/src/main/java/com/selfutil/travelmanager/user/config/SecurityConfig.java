package com.selfutil.travelmanager.user.config;

import com.selfutil.travelmanager.user.security.AdminKeyAuthFilter;
import com.selfutil.travelmanager.user.security.JwtAuthenticationFilter;
import com.selfutil.travelmanager.user.security.RateLimitFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.http.HttpStatus;

/**
 * Spring Security configuration (layer: config) for the whole service. Defines: which paths are
 * public vs. require a valid JWT, the password-hashing algorithm, and the order in which the
 * app's custom filters run relative to Spring Security's own authentication filter.
 *
 * <p>The service is stateless (no HTTP session, no CSRF token — {@code SessionCreationPolicy.STATELESS}
 * plus CSRF disabled) since every authenticated request instead carries a bearer JWT.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** Populates the security context from a valid {@code Authorization: Bearer} JWT, if present. */
    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    /** Gates {@code /api/v1/admin/**} with the {@code X-Admin-Key} header instead of JWT. */
    private final AdminKeyAuthFilter adminKeyAuthFilter;

    /** Enforces per-IP request quotas on the public auth/admin endpoints. */
    private final RateLimitFilter rateLimitFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter, AdminKeyAuthFilter adminKeyAuthFilter,
                           RateLimitFilter rateLimitFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.adminKeyAuthFilter = adminKeyAuthFilter;
        this.rateLimitFilter = rateLimitFilter;
    }

    /**
     * @return a {@link BCryptPasswordEncoder} — the one-way hash used for both user account
     *         passwords ({@code User.passwordHash}) and admin-generated reset passwords; never
     *         reversible, so even the admin cannot recover a user's original password (only
     *         overwrite it — see docs/CLAUDE.md §6.1)
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Builds the HTTP security filter chain: disables CSRF and sessions (stateless JWT auth),
     * declares which path patterns are public, maps unauthenticated access to a plain
     * {@code 401} (rather than redirecting to a login page, which makes no sense for a pure
     * REST API), and wires in this service's three custom filters — all three are inserted
     * <em>before</em> {@code UsernamePasswordAuthenticationFilter} so they run ahead of Spring
     * Security's own authentication step, in this order: rate limiting, then admin-key check,
     * then JWT parsing. Rate limiting runs first so that requests already over quota are
     * rejected before doing any auth-related work.
     *
     * @param http Spring Security's fluent configuration builder
     * @return the configured filter chain
     * @throws Exception propagated from the underlying {@code HttpSecurity} builder methods
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        // Admin endpoints are gated by AdminKeyAuthFilter (X-Admin-Key), not JWT.
                        .requestMatchers("/api/v1/admin/**").permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(handling -> handling
                        .defaultAuthenticationEntryPointFor(
                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                                request -> true)
                )
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(adminKeyAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
