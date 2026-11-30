package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.dto.response.AdminResetPasswordResponse;
import com.selfutil.travelmanager.user.entity.User;
import com.selfutil.travelmanager.user.exception.UserNotFoundException;
import com.selfutil.travelmanager.user.repository.UserRepository;
import com.selfutil.travelmanager.user.util.RandomPasswordGenerator;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Business-logic service (layer: service) for "Quên mật khẩu" without email/SMS OTP: the request
 * is parked in Redis with a TTL and the admin is notified via Telegram; the admin then resets
 * the password manually through the admin-only endpoint — or the inline Telegram button, which
 * calls {@link #resetPassword} the exact same way (see {@link TelegramUpdatePoller}) — see
 * docs/CLAUDE.md §5. Backs both {@code AuthController.forgotPassword} (creates the request) and
 * {@code AdminController.resetPassword} (resolves it).
 */
@Service
public class PasswordResetService {

    /** Redis key prefix for a pending reset request hash: {@code password_reset:{requestId}}. */
    private static final String REQUEST_KEY_PREFIX = "password_reset:";

    /**
     * How long an unresolved reset request stays valid before Redis auto-expires it. Chosen so
     * an admin who's away for a day still has time to act, while a truly abandoned/forgotten
     * request doesn't linger in Redis forever.
     */
    private static final Duration REQUEST_TTL = Duration.ofHours(24);

    private final RedisTemplate<String, String> redisTemplate;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final TelegramNotifierService telegramNotifierService;

    public PasswordResetService(RedisTemplate<String, String> redisTemplate,
                                 UserRepository userRepository,
                                 PasswordEncoder passwordEncoder,
                                 TokenService tokenService,
                                 TelegramNotifierService telegramNotifierService) {
        this.redisTemplate = redisTemplate;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.telegramNotifierService = telegramNotifierService;
    }

    /**
     * Starts a forgot-password request. Called by {@code AuthController.forgotPassword} on
     * {@code POST /api/v1/auth/forgot-password}.
     *
     * <p>Algorithm: verify the phone number is registered (this endpoint does reveal that via a
     * 404, unlike login's deliberately generic error — acceptable at family/friends scale where
     * knowing "you're not registered, go sign up instead" is more helpful than hiding it);
     * generate a random {@code requestId} (UUID); store a Redis hash
     * {@code password_reset:{requestId} → {phoneNumber, status, createdAt}} with a 24h TTL (see
     * {@link #REQUEST_TTL}) so an unresolved request self-expires; then fire the Telegram
     * notification (with the inline "🔁 Cấp lại mật khẩu" button) to the admin.
     *
     * @param phoneNumber the account requesting a reset
     * @return the generated {@code requestId} (currently unused by the caller — the value that
     *         matters travels to the admin via the Telegram message, not the HTTP response,
     *         since {@code /forgot-password} returns {@code 202} with no body)
     * @throws UserNotFoundException if the phone number isn't registered
     */
    public String createResetRequest(String phoneNumber) {
        if (!userRepository.existsByPhoneNumber(phoneNumber)) {
            throw new UserNotFoundException("Không tìm thấy người dùng với số điện thoại này");
        }

        String requestId = UUID.randomUUID().toString();
        String key = REQUEST_KEY_PREFIX + requestId;

        hashOps().putAll(key, Map.of(
                "phoneNumber", phoneNumber,
                "status", "PENDING",
                "createdAt", Instant.now().toString()));
        redisTemplate.expire(key, REQUEST_TTL);

        telegramNotifierService.notifyPasswordResetRequest(phoneNumber, requestId);
        return requestId;
    }

    /**
     * Resets a user's password to a freshly generated random value. Called by
     * {@code AdminController.resetPassword} (admin calling directly with {@code X-Admin-Key})
     * and by {@link TelegramUpdatePoller#handleCallbackQuery} (admin pressing the inline
     * Telegram button — same method, {@code phoneNumber} argument {@code null} in that path
     * since only a {@code requestId} is available from the button's callback data).
     *
     * <p>Algorithm: resolve the target phone number (direct, or via the stored reset request —
     * see {@link #resolvePhoneNumber}); look up the user; generate a random password
     * ({@link RandomPasswordGenerator#generate()}), hash it with BCrypt, and overwrite
     * {@code User.passwordHash}; revoke every refresh token the user currently holds
     * ({@link TokenService#revokeAllForUser}) so old sessions can't keep using the abandoned
     * password's tokens; and — only when resolved via {@code requestId} — delete that request's
     * Redis key so the same request cannot be used twice (a repeat press of the Telegram button,
     * or a repeat admin call with the same {@code requestId}, then hits the "not found/expired"
     * path below instead of silently generating yet another password).
     *
     * @param phoneNumber directly reset this phone number, bypassing any request lookup; may be
     *                     {@code null}/blank if {@code requestId} is given instead
     * @param requestId    resolve the phone number from this pending request's Redis record; may
     *                      be {@code null}/blank if {@code phoneNumber} is given directly
     * @return the affected phone number and the new plain-text password (see
     *         {@link AdminResetPasswordResponse}'s Javadoc for why this is the one place in the
     *         API a plain-text password appears)
     * @throws UserNotFoundException if {@code phoneNumber} doesn't resolve to a user, or
     *                                 {@code requestId} doesn't exist / already expired (24h TTL)
     *                                 / was already resolved (its key gets deleted on success)
     * @throws IllegalArgumentException if neither {@code phoneNumber} nor {@code requestId} is
     *                                    provided
     */
    @Transactional
    public AdminResetPasswordResponse resetPassword(String phoneNumber, String requestId) {
        String resolvedPhoneNumber = resolvePhoneNumber(phoneNumber, requestId);

        User user = userRepository.findByPhoneNumber(resolvedPhoneNumber)
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng với số điện thoại này"));

        String newPassword = RandomPasswordGenerator.generate();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        tokenService.revokeAllForUser(user.getId());

        if (requestId != null && !requestId.isBlank()) {
            redisTemplate.delete(REQUEST_KEY_PREFIX + requestId);
        }

        return new AdminResetPasswordResponse(resolvedPhoneNumber, newPassword);
    }

    /**
     * Resolves which phone number {@link #resetPassword} should act on: a directly-given
     * {@code phoneNumber} takes precedence (no Redis lookup needed at all), otherwise the
     * {@code requestId} is used to read the {@code phoneNumber} field back out of its Redis hash.
     *
     * @param phoneNumber direct phone number, possibly null/blank
     * @param requestId   request id to resolve via Redis, possibly null/blank
     * @return the resolved phone number
     * @throws UserNotFoundException if {@code requestId} was given but has no matching Redis key
     *                                 (expired or unknown)
     * @throws IllegalArgumentException if both arguments are null/blank
     */
    private String resolvePhoneNumber(String phoneNumber, String requestId) {
        if (phoneNumber != null && !phoneNumber.isBlank()) {
            return phoneNumber;
        }
        if (requestId != null && !requestId.isBlank()) {
            String storedPhoneNumber = hashOps().get(REQUEST_KEY_PREFIX + requestId, "phoneNumber");
            if (storedPhoneNumber == null) {
                throw new UserNotFoundException("Yêu cầu quên mật khẩu không tồn tại hoặc đã hết hạn");
            }
            return storedPhoneNumber;
        }
        throw new IllegalArgumentException("Cần cung cấp phoneNumber hoặc requestId");
    }

    /** @return hash operations view over the shared {@code RedisTemplate}, for reset-request records */
    private HashOperations<String, String, String> hashOps() {
        return redisTemplate.opsForHash();
    }
}
