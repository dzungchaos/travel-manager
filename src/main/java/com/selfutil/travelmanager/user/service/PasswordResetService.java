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
 * "Quên mật khẩu" without email/SMS OTP: the request is parked in Redis with a TTL
 * and the admin is notified via Telegram; the admin then resets the password manually
 * through the admin-only endpoint (see docs/CLAUDE.md §5).
 */
@Service
public class PasswordResetService {

    private static final String REQUEST_KEY_PREFIX = "password_reset:";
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

    private HashOperations<String, String, String> hashOps() {
        return redisTemplate.opsForHash();
    }
}
