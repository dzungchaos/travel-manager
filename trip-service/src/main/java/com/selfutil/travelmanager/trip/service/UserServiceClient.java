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
 * Layer: service (external client). Calls user-service directly (internal, not through the
 * Gateway — see trip-service/CLAUDE.md §1) to validate friendship and resolve display names.
 * Forwards the caller's own JWT rather than using a separate service credential, since every
 * call is naturally scoped to "the currently logged-in user".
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

    /**
     * Called by {@code TripMemberService#addMember} to gate the add-member flow. Always
     * calls user-service live (never cached) — friendship status can change at any moment,
     * and this check is the actual authorization gate for adding someone to a trip, so a
     * stale cached "yes" would be a real security bug, unlike display-name caching which is
     * purely cosmetic.
     *
     * @param bearerToken the caller's raw {@code Authorization} header value, forwarded as-is
     * @param targetUserId the user id being checked for friendship with the caller
     * @return {@code true} if {@code targetUserId} appears in the caller's
     *         {@code GET /api/v1/friends} list from user-service
     * @throws ExternalServiceException if the call to user-service fails (network error, timeout, non-2xx)
     */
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

    /**
     * Called anywhere a display name/avatar needs to be resolved for a user id (trip member
     * lists, expense payer/split names, settlement transaction parties, the Excel export).
     * Checks a 10-minute Redis cache (key {@code user_cache:<userId>}, JSON-serialized
     * {@link UserSummary}) before calling user-service; a cache hit skips the HTTP call
     * entirely. Caching is safe here (unlike {@link #isFriend}) because a display name being
     * up to 10 minutes stale has no security consequence — worst case a stale name briefly
     * shows in the UI.
     *
     * <p>A corrupt/unparseable cache entry is treated as a cache miss (falls through to
     * re-fetch from user-service) rather than failing the request, and a failure to write the
     * freshly-fetched value back to the cache is likewise swallowed — caching is best-effort,
     * never allowed to turn a successful lookup into a failed one.
     *
     * @param bearerToken the caller's raw {@code Authorization} header value, forwarded as-is
     * @param userId      the user id to resolve
     * @return the user's summary, or {@code null} if user-service returned no body for this id
     * @throws ExternalServiceException if the call to user-service fails (network error, timeout, non-2xx)
     */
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
