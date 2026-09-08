package com.selfutil.travelmanager.finance.config;

import com.selfutil.travelmanager.finance.security.JwtAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Config layer: Spring Security setup. finance-service acts as a JWT resource server — every
 * endpoint requires a valid access token issued by user-service. The Gateway already filters
 * unauthenticated calls, but finance-service re-verifies independently rather than trusting it
 * blindly (same reasoning as trip-service — see {@code docs/ARCHITECTURE.md} §13).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    /** @param jwtAuthenticationFilter verifies the {@code Authorization} header on every request. */
    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    /**
     * Builds the filter chain: CSRF disabled (stateless JSON API, no cookies/sessions), stateless
     * session policy (no {@code HttpSession} ever created), {@code /actuator/health} open for
     * infra checks, everything else requires authentication, unauthenticated requests get a bare
     * 401 rather than a redirect, and {@link JwtAuthenticationFilter} runs before Spring
     * Security's own username/password filter so the JWT-derived authentication is already in the
     * context by the time authorization is evaluated.
     *
     * @param http the security configuration builder, supplied by Spring Security.
     * @return the assembled filter chain.
     * @throws Exception propagated from the underlying {@code HttpSecurity} builder calls.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(handling -> handling
                        .defaultAuthenticationEntryPointFor(
                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                                request -> true)
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
