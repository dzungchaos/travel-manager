package com.selfutil.travelmanager.user.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.selfutil.travelmanager.user.config.TelegramConfig;
import com.selfutil.travelmanager.user.dto.response.AdminResetPasswordResponse;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

/**
 * Long-polls Telegram's {@code getUpdates} for button presses on the "Cấp lại mật khẩu" inline
 * keyboard sent by {@link TelegramNotifierService#notifyPasswordResetRequest}, letting the admin
 * resolve a forgot-password request without leaving the chat. Deliberately polling rather than
 * registering a webhook — this app isn't always running (see docs/DEPLOYMENT.md) and a webhook
 * would mean exposing a new public, unauthenticated-by-JWT endpoint that can trigger a password
 * reset; polling needs no inbound endpoint at all.
 */
@Component
public class TelegramUpdatePoller {

    private static final Logger log = LoggerFactory.getLogger(TelegramUpdatePoller.class);
    private static final String API_BASE_URL = "https://api.telegram.org";
    private static final Duration LONG_POLL_TIMEOUT = Duration.ofSeconds(30);

    private final TelegramConfig telegramConfig;
    private final PasswordResetService passwordResetService;
    private final TelegramNotifierService telegramNotifierService;
    private final RestClient restClient;

    private volatile boolean running = true;
    private Thread pollThread;

    public TelegramUpdatePoller(TelegramConfig telegramConfig,
                                 PasswordResetService passwordResetService,
                                 TelegramNotifierService telegramNotifierService) {
        this.telegramConfig = telegramConfig;
        this.passwordResetService = passwordResetService;
        this.telegramNotifierService = telegramNotifierService;
        // Read timeout must exceed the long-poll timeout requested from Telegram, or every
        // call would spuriously time out client-side before Telegram ever responds.
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(LONG_POLL_TIMEOUT.plusSeconds(10));
        this.restClient = RestClient.builder().baseUrl(API_BASE_URL).requestFactory(requestFactory).build();
    }

    @PostConstruct
    void start() {
        if (telegramConfig.botToken() == null || telegramConfig.botToken().isBlank()) {
            log.warn("TELEGRAM_BOT_TOKEN chưa cấu hình — không khởi động polling nút Telegram");
            return;
        }
        pollThread = new Thread(this::pollLoop, "telegram-update-poller");
        pollThread.setDaemon(true);
        pollThread.start();
    }

    @PreDestroy
    void stop() {
        running = false;
        if (pollThread != null) {
            pollThread.interrupt();
        }
    }

    private void pollLoop() {
        long offset = 0;
        while (running) {
            try {
                long currentOffset = offset;
                TelegramGetUpdatesResponse response = restClient.get()
                        .uri(uriBuilder -> uriBuilder.path("/bot{token}/getUpdates")
                                .queryParam("timeout", LONG_POLL_TIMEOUT.toSeconds())
                                .queryParam("offset", currentOffset)
                                .build(telegramConfig.botToken()))
                        .retrieve()
                        .body(TelegramGetUpdatesResponse.class);

                if (response == null || response.result() == null) {
                    continue;
                }
                for (TelegramUpdate update : response.result()) {
                    offset = Math.max(offset, update.updateId() + 1);
                    if (update.callbackQuery() != null) {
                        handleCallbackQuery(update.callbackQuery());
                    }
                }
            } catch (Exception e) {
                if (running) {
                    log.error("Lỗi khi polling Telegram updates, thử lại sau 5 giây", e);
                    sleepQuietly(Duration.ofSeconds(5));
                }
            }
        }
    }

    void handleCallbackQuery(TelegramCallbackQuery callbackQuery) {
        String data = callbackQuery.data();
        if (data == null || !data.startsWith(TelegramNotifierService.RESET_PASSWORD_CALLBACK_PREFIX)) {
            return;
        }

        if (!isFromTrustedAdmin(callbackQuery)) {
            log.warn("Bỏ qua callback Telegram từ người dùng không đáng tin cậy: from.id={}",
                    callbackQuery.from() == null ? null : callbackQuery.from().id());
            telegramNotifierService.answerCallbackQuery(callbackQuery.id(), "Không có quyền", true);
            return;
        }

        String requestId = data.substring(TelegramNotifierService.RESET_PASSWORD_CALLBACK_PREFIX.length());
        long chatId = callbackQuery.message().chat().id();
        long messageId = callbackQuery.message().messageId();

        try {
            AdminResetPasswordResponse result = passwordResetService.resetPassword(null, requestId);
            telegramNotifierService.editMessageText(chatId, messageId, """
                    ✅ Đã cấp lại mật khẩu
                    Số điện thoại: %s
                    Mật khẩu mới: %s""".formatted(result.phoneNumber(), result.newPassword()));
            telegramNotifierService.answerCallbackQuery(callbackQuery.id(), "Đã cấp lại mật khẩu", false);
        } catch (Exception e) {
            // Most commonly: the request already expired (24h TTL) or was already resolved
            // (resetPassword deletes the Redis key on success, so a double-press lands here too).
            log.warn("Không thể cấp lại mật khẩu qua callback Telegram (requestId={}): {}", requestId, e.getMessage());
            telegramNotifierService.answerCallbackQuery(callbackQuery.id(),
                    "Yêu cầu không tồn tại hoặc đã được xử lý", true);
        }
    }

    /**
     * Defense in depth: this is a private single-admin bot, but the token/chat could still leak
     * or the bot could be added elsewhere — never trust a callback's sender without checking it's
     * the same Telegram account {@code TELEGRAM_ADMIN_CHAT_ID} was configured for, since a button
     * press here directly resets a user's password.
     */
    private boolean isFromTrustedAdmin(TelegramCallbackQuery callbackQuery) {
        if (callbackQuery.from() == null) {
            return false;
        }
        try {
            long trustedChatId = Long.parseLong(telegramConfig.adminChatId());
            return callbackQuery.from().id() == trustedChatId;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static void sleepQuietly(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramGetUpdatesResponse(boolean ok, List<TelegramUpdate> result) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramUpdate(@JsonProperty("update_id") long updateId,
                           @JsonProperty("callback_query") TelegramCallbackQuery callbackQuery) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramCallbackQuery(String id, TelegramUser from, TelegramMessage message, String data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramUser(long id) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramMessage(@JsonProperty("message_id") long messageId, TelegramChat chat) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramChat(long id) {
    }
}
