package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.exception.ExternalServiceException;
import com.selfutil.travelmanager.trip.service.external.FriendSummary;
import com.selfutil.travelmanager.trip.service.external.UserSummary;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Arrays;

/**
 * Calls user-service directly (internal, not through the Gateway — see
 * trip-service/CLAUDE.md §1) to validate friendship and resolve display names.
 * Forwards the caller's own JWT rather than using a separate service credential,
 * since every call is naturally scoped to "the currently logged-in user".
 */
@Service
public class UserServiceClient {

    private static final String CACHE_PREFIX = "user_cache:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);

    private final RestClient userServiceRestClient;
    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;

    public UserServiceClient(RestClient userServiceRestClient,
                              RedisTemplate<String, String> redisTemplate,
                              ObjectMapper objectMapper) {
        this.userServiceRestClient = userServiceRestClient;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public boolean isFriend(String bearerToken, Long targetUserId) {
        FriendSummary[] friends;
        try {
            friends = userServiceRestClient.get()
                    .uri("/api/v1/friends")
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .body(FriendSummary[].class);
        } catch (RestClientException e) {
            throw new ExternalServiceException("Không thể xác thực bạn bè qua user-service", e);
        }
        return friends != null && Arrays.stream(friends).anyMatch(f -> targetUserId.equals(f.userId()));
    }

    public UserSummary getUser(String bearerToken, Long userId) {
        String cacheKey = CACHE_PREFIX + userId;
        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached, UserSummary.class);
            } catch (JacksonException ignored) {
                // fall through and re-fetch on a corrupt cache entry
            }
        }

        UserSummary user;
        try {
            user = userServiceRestClient.get()
                    .uri("/api/v1/users/{id}", userId)
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .body(UserSummary.class);
        } catch (RestClientException e) {
            throw new ExternalServiceException("Không thể lấy thông tin người dùng từ user-service", e);
        }

        if (user != null) {
            try {
                redisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(user), CACHE_TTL);
            } catch (JacksonException ignored) {
                // caching is best-effort; serving the freshly-fetched value still succeeds
            }
        }
        return user;
    }
}
