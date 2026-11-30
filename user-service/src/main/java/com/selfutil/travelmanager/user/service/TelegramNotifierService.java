package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.config.TelegramConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Business-logic service (layer: service) that sends outbound messages to the admin's Telegram
 * chat via the Telegram Bot API (docs/CLAUDE.md §5), and the two low-level API calls
 * ({@link #editMessageText}, {@link #answerCallbackQuery}) {@link TelegramUpdatePoller} uses to
 * react to the admin pressing the inline "🔁 Cấp lại mật khẩu" button. Every public "notify"
 * method here is best-effort: a failed Telegram call is logged and swallowed, never propagated,
 * so a Telegram outage never blocks registration, forgot-password, or the admin-key filter (see
 * each method's Javadoc for exactly why that trade-off is safe in its context).
 */
@Service
public class TelegramNotifierService {

    private static final Logger log = LoggerFactory.getLogger(TelegramNotifierService.class);
    private static final String API_BASE_URL = "https://api.telegram.org";

    /**
     * Prefix for the inline button's {@code callback_data}, e.g.
     * {@code "reset_password:<requestId>"}. Shared with {@link TelegramUpdatePoller}, which
     * strips this prefix off an incoming callback to recover the {@code requestId} — package-
     * private since only that class (same package) needs it.
     */
    static final String RESET_PASSWORD_CALLBACK_PREFIX = "reset_password:";

    private final TelegramConfig telegramConfig;
    private final RestClient restClient;

    public TelegramNotifierService(TelegramConfig telegramConfig) {
        this.telegramConfig = telegramConfig;
        // Explicit timeout — sendMessage() is called synchronously from the request thread of
        // /register, /auth/forgot-password, and the admin-key filter; without a bound, a slow
        // or unresponsive Telegram API (e.g. a cold TLS handshake on the first-ever call) can
        // hang those endpoints far past what callers/Gateway expect, even though a failed
        // Telegram send is already treated as best-effort and never fails the request itself.
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().baseUrl(API_BASE_URL).requestFactory(requestFactory).build();
    }

    /**
     * Notifies the admin of a new forgot-password request. Called by
     * {@code PasswordResetService.createResetRequest} right after the request is stored in
     * Redis. Includes an inline "🔁 Cấp lại mật khẩu" button ({@code callback_data} =
     * {@link #RESET_PASSWORD_CALLBACK_PREFIX} + {@code requestId}) so the admin can resolve the
     * request directly from Telegram without needing Postman/curl — {@link TelegramUpdatePoller}
     * handles the button press.
     *
     * @param phoneNumber the account that requested a reset
     * @param requestId    the Redis request id, embedded in both the message text and the
     *                      button's callback data
     */
    public void notifyPasswordResetRequest(String phoneNumber, String requestId) {
        String text = """
                🔑 Yêu cầu quên mật khẩu
                Số điện thoại: %s
                Thời điểm: %s
                Request ID: %s""".formatted(phoneNumber, java.time.Instant.now(), requestId);
        Map<String, Object> replyMarkup = Map.of(
                "inline_keyboard", List.of(List.of(Map.of(
                        "text", "🔁 Cấp lại mật khẩu",
                        "callback_data", RESET_PASSWORD_CALLBACK_PREFIX + requestId))));
        sendMessage(text, replyMarkup, "reset request phone=" + phoneNumber);
    }

    /**
     * Notifies the admin of a newly registered account. Called by
     * {@code AuthService.register} right after the new {@code User} row is persisted. Purely
     * informational (no button) — visibility for the admin, not an action to take.
     *
     * @param phoneNumber the new account's phone number
     * @param displayName the new account's display name
     */
    public void notifyNewRegistration(String phoneNumber, String displayName) {
        String text = """
                🆕 Tài khoản mới đăng ký
                Tên hiển thị: %s
                Số điện thoại: %s
                Thời điểm: %s""".formatted(displayName, phoneNumber, java.time.Instant.now());
        sendMessage(text, null, "new registration phone=" + phoneNumber);
    }

    /**
     * Alerts the admin in real time that a request to an admin endpoint presented a wrong or
     * missing {@code X-Admin-Key}. Called by {@code AdminKeyAuthFilter} on every rejected admin
     * request. X-Admin-Key is a single static secret with no rotation (docs/ARCHITECTURE.md
     * §14) — this is the compensating control: if it ever leaks and gets probed/guessed, the
     * admin finds out in real time instead of being silently exposed indefinitely.
     *
     * @param clientIp the caller's resolved IP (see {@code util.ClientIpResolver})
     * @param path     the requested path (e.g. {@code /api/v1/admin/reset-password})
     */
    public void notifyAdminKeyMismatch(String clientIp, String path) {
        String text = """
                ⚠️ Sai X-Admin-Key
                Endpoint: %s
                IP: %s
                Thời điểm: %s""".formatted(path, clientIp, java.time.Instant.now());
        sendMessage(text, null, "admin key mismatch from ip=" + clientIp);
    }

    /**
     * Replaces the original notification's text and strips its inline keyboard (Telegram removes
     * the button automatically once the message text is edited without a new
     * {@code reply_markup}) after it's been acted on. Called by
     * {@link TelegramUpdatePoller#handleCallbackQuery} once a password reset via the inline
     * button succeeds, so the chat shows "✅ Đã cấp lại mật khẩu" instead of leaving a stale,
     * still-clickable button behind.
     *
     * @param chatId    the Telegram chat containing the message (from the callback query)
     * @param messageId the message to edit (from the callback query)
     * @param text      the new message text
     */
    void editMessageText(long chatId, long messageId, String text) {
        if (telegramConfig.botToken() == null || telegramConfig.botToken().isBlank()) {
            return;
        }
        try {
            restClient.post()
                    .uri("/bot{token}/editMessageText", telegramConfig.botToken())
                    .body(Map.of(
                            "chat_id", chatId,
                            "message_id", messageId,
                            "text", text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Sửa tin nhắn Telegram thất bại (chatId={}, messageId={})", chatId, messageId, e);
        }
    }

    /**
     * Dismisses the button's loading spinner in the admin's Telegram client; {@code text} (if
     * any) shows as a small popup/toast. Called by
     * {@link TelegramUpdatePoller#handleCallbackQuery} at the end of every callback handling
     * path (success, permission denied, already-expired/used) — Telegram requires every
     * {@code callback_query} to eventually be answered, or the client-side button keeps
     * spinning indefinitely.
     *
     * @param callbackQueryId the id of the callback query being answered (from the button press)
     * @param text            short feedback text for the popup/toast, or {@code null}/empty for
     *                        none
     * @param showAlert       {@code true} to force a blocking alert dialog instead of a
     *                        transient toast — used for the error paths (permission denied,
     *                        already resolved) so the admin doesn't miss them
     */
    void answerCallbackQuery(String callbackQueryId, String text, boolean showAlert) {
        if (telegramConfig.botToken() == null || telegramConfig.botToken().isBlank()) {
            return;
        }
        try {
            restClient.post()
                    .uri("/bot{token}/answerCallbackQuery", telegramConfig.botToken())
                    .body(Map.of(
                            "callback_query_id", callbackQueryId,
                            "text", text == null ? "" : text,
                            "show_alert", showAlert))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Trả lời callback Telegram thất bại (callbackQueryId={})", callbackQueryId, e);
        }
    }

    /**
     * Shared implementation behind {@link #notifyPasswordResetRequest},
     * {@link #notifyNewRegistration}, and {@link #notifyAdminKeyMismatch} — calls Telegram's
     * {@code sendMessage} API. No-ops with a warning log if {@code TELEGRAM_BOT_TOKEN} isn't
     * configured (so the rest of the app keeps working without Telegram set up), and swallows
     * any request failure (network error, Telegram API error) after logging it — every caller of
     * this method treats a Telegram notification as best-effort, never as something that should
     * fail the triggering business operation (registration, forgot-password, admin-key check).
     *
     * @param text        the message text to send
     * @param replyMarkup optional inline keyboard payload (Telegram's {@code reply_markup}
     *                     shape), or {@code null} for a plain message with no buttons
     * @param logContext  short human-readable context appended to log lines, to make failures
     *                     traceable back to which notification attempt failed
     */
    private void sendMessage(String text, Map<String, Object> replyMarkup, String logContext) {
        if (telegramConfig.botToken() == null || telegramConfig.botToken().isBlank()) {
            log.warn("TELEGRAM_BOT_TOKEN chưa cấu hình — bỏ qua thông báo Telegram ({})", logContext);
            return;
        }

        try {
            Map<String, Object> body = replyMarkup == null
                    ? Map.of("chat_id", telegramConfig.adminChatId(), "text", text)
                    : Map.of("chat_id", telegramConfig.adminChatId(), "text", text, "reply_markup", replyMarkup);
            restClient.post()
                    .uri("/bot{token}/sendMessage", telegramConfig.botToken())
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Gửi thông báo Telegram thất bại ({})", logContext, e);
        }
    }
}
