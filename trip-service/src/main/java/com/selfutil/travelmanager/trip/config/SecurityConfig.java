package com.selfutil.travelmanager.trip.config;

import com.selfutil.travelmanager.trip.security.JwtAuthenticationFilter;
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
 * Layer: config. trip-service acts as a JWT resource server: every endpoint requires a
 * valid access token issued by user-service. The Gateway already filters unauthenticated
 * calls, but trip-service re-verifies independently rather than trusting it blindly
 * (see trip-service/CLAUDE.md §6).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    /**
     * Defines the security filter chain: CSRF disabled (stateless JSON API, no cookie-based
     * sessions), stateless session policy (no {@code HttpSession} ever created), health
     * checks left public for infra monitoring, everything else requires authentication, a
     * bare {@code 401} (no redirect) on missing/invalid auth, and {@link JwtAuthenticationFilter}
     * inserted before Spring Security's default username/password filter to populate the
     * {@code SecurityContext} from the JWT instead.
     *
     * @param http Spring Security's fluent configuration builder
     * @return the configured filter chain
     * @throws Exception propagated from the underlying {@code HttpSecurity} builder calls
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
