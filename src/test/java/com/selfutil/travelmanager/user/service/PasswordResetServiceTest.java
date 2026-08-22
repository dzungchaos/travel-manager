package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.dto.response.AdminResetPasswordResponse;
import com.selfutil.travelmanager.user.entity.User;
import com.selfutil.travelmanager.user.exception.UserNotFoundException;
import com.selfutil.travelmanager.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    private static final String PHONE = "0900000001";

    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private HashOperations<String, String, String> hashOperations;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TokenService tokenService;
    @Mock
    private TelegramNotifierService telegramNotifierService;

    private PasswordResetService passwordResetService;

    @BeforeEach
    void setUp() {
        passwordResetService = new PasswordResetService(
                redisTemplate, userRepository, passwordEncoder, tokenService, telegramNotifierService);
    }

    @Test
    void createResetRequest_storesInRedisWithTtlAndNotifiesTelegram() {
        when(userRepository.existsByPhoneNumber(PHONE)).thenReturn(true);
        when(redisTemplate.<String, String>opsForHash()).thenReturn(hashOperations);

        String requestId = passwordResetService.createResetRequest(PHONE);

        assertThat(requestId).isNotBlank();
        verify(hashOperations).putAll(eq("password_reset:" + requestId), any());
        verify(redisTemplate).expire("password_reset:" + requestId, Duration.ofHours(24));
        verify(telegramNotifierService).notifyPasswordResetRequest(PHONE, requestId);
    }

    @Test
    void createResetRequest_unknownPhoneNumber_throws() {
        when(userRepository.existsByPhoneNumber(PHONE)).thenReturn(false);

        assertThatThrownBy(() -> passwordResetService.createResetRequest(PHONE))
                .isInstanceOf(UserNotFoundException.class);

        verifyNoTelegramNotificationSent();
    }

    @Test
    void resetPassword_byRequestId_resolvesPhoneAndConsumesRequest() {
        String requestId = "req-1";
        when(redisTemplate.<String, String>opsForHash()).thenReturn(hashOperations);
        when(hashOperations.get("password_reset:" + requestId, "phoneNumber")).thenReturn(PHONE);

        User user = User.builder().id(1L).phoneNumber(PHONE).passwordHash("old-hash").build();
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode(anyString())).thenReturn("new-hash");

        AdminResetPasswordResponse response = passwordResetService.resetPassword(null, requestId);

        assertThat(response.phoneNumber()).isEqualTo(PHONE);
        assertThat(response.newPassword()).isNotBlank();
        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        verify(tokenService).revokeAllForUser(1L);
        verify(redisTemplate).delete("password_reset:" + requestId);
    }

    @Test
    void resetPassword_byExpiredOrUnknownRequestId_throws() {
        String requestId = "expired-req";
        when(redisTemplate.<String, String>opsForHash()).thenReturn(hashOperations);
        when(hashOperations.get("password_reset:" + requestId, "phoneNumber")).thenReturn(null);

        assertThatThrownBy(() -> passwordResetService.resetPassword(null, requestId))
                .isInstanceOf(UserNotFoundException.class);

        verify(userRepository, never()).findByPhoneNumber(any());
        verify(tokenService, never()).revokeAllForUser(any());
    }

    @Test
    void resetPassword_byPhoneNumberDirectly_doesNotTouchRequestKey() {
        User user = User.builder().id(2L).phoneNumber(PHONE).passwordHash("old-hash").build();
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode(anyString())).thenReturn("new-hash");

        passwordResetService.resetPassword(PHONE, null);

        verify(redisTemplate, never()).delete(anyString());
        verify(tokenService).revokeAllForUser(2L);
    }

    @Test
    void resetPassword_userNotFoundForPhoneNumber_throws() {
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> passwordResetService.resetPassword(PHONE, null))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void resetPassword_withoutPhoneNumberOrRequestId_throwsIllegalArgument() {
        assertThatThrownBy(() -> passwordResetService.resetPassword(null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private void verifyNoTelegramNotificationSent() {
        org.mockito.Mockito.verifyNoInteractions(telegramNotifierService);
    }
}
