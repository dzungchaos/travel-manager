package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.config.TelegramConfig;
import com.selfutil.travelmanager.user.dto.response.AdminResetPasswordResponse;
import com.selfutil.travelmanager.user.exception.UserNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TelegramUpdatePollerTest {

    private static final long TRUSTED_ADMIN_ID = 111222333L;
    private static final String REQUEST_ID = "req-1";

    @Mock
    private PasswordResetService passwordResetService;
    @Mock
    private TelegramNotifierService telegramNotifierService;

    private TelegramUpdatePoller poller;

    @BeforeEach
    void setUp() {
        TelegramConfig telegramConfig = new TelegramConfig("bot-token", String.valueOf(TRUSTED_ADMIN_ID));
        poller = new TelegramUpdatePoller(telegramConfig, passwordResetService, telegramNotifierService);
    }

    @Test
    void handleCallbackQuery_notResetPasswordButton_ignoredEntirely() {
        var callbackQuery = callbackQueryFrom(TRUSTED_ADMIN_ID, "some_other_button:abc");

        poller.handleCallbackQuery(callbackQuery);

        verify(passwordResetService, never()).resetPassword(anyString(), anyString());
        verify(telegramNotifierService, never()).answerCallbackQuery(anyString(), anyString(), anyBoolean());
    }

    @Test
    void handleCallbackQuery_trustedAdmin_resetSucceeds_editsMessageAndAnswersCallback() {
        var callbackQuery = callbackQueryFrom(TRUSTED_ADMIN_ID,
                TelegramNotifierService.RESET_PASSWORD_CALLBACK_PREFIX + REQUEST_ID);
        when(passwordResetService.resetPassword(null, REQUEST_ID))
                .thenReturn(new AdminResetPasswordResponse("0900000001", "newPass123"));

        poller.handleCallbackQuery(callbackQuery);

        verify(telegramNotifierService).editMessageText(eq(999L), eq(555L), anyString());
        verify(telegramNotifierService).answerCallbackQuery(eq("cb-1"), anyString(), eq(false));
    }

    @Test
    void handleCallbackQuery_untrustedSender_deniedWithoutTouchingPasswordReset() {
        var callbackQuery = callbackQueryFrom(999999999L,
                TelegramNotifierService.RESET_PASSWORD_CALLBACK_PREFIX + REQUEST_ID);

        poller.handleCallbackQuery(callbackQuery);

        verify(passwordResetService, never()).resetPassword(anyString(), anyString());
        verify(telegramNotifierService, never()).editMessageText(anyLong(), anyLong(), anyString());
        verify(telegramNotifierService).answerCallbackQuery(eq("cb-1"), anyString(), eq(true));
    }

    @Test
    void handleCallbackQuery_requestAlreadyExpiredOrUsed_answersWithAlertOnly() {
        var callbackQuery = callbackQueryFrom(TRUSTED_ADMIN_ID,
                TelegramNotifierService.RESET_PASSWORD_CALLBACK_PREFIX + REQUEST_ID);
        when(passwordResetService.resetPassword(null, REQUEST_ID))
                .thenThrow(new UserNotFoundException("Yêu cầu quên mật khẩu không tồn tại hoặc đã hết hạn"));

        poller.handleCallbackQuery(callbackQuery);

        verify(telegramNotifierService, never()).editMessageText(anyLong(), anyLong(), anyString());
        verify(telegramNotifierService).answerCallbackQuery(eq("cb-1"), anyString(), eq(true));
    }

    private static TelegramUpdatePoller.TelegramCallbackQuery callbackQueryFrom(long fromUserId, String data) {
        return new TelegramUpdatePoller.TelegramCallbackQuery(
                "cb-1",
                new TelegramUpdatePoller.TelegramUser(fromUserId),
                new TelegramUpdatePoller.TelegramMessage(555L, new TelegramUpdatePoller.TelegramChat(999L)),
                data);
    }
}
