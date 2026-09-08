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

    /**
     * How long each {@code getUpdates} call asks Telegram to hold the connection open waiting
     * for a new update before responding empty (Telegram's own long-poll parameter). The
     * request-level read timeout below is set comfortably longer than this so the client never
     * times out before Telegram would have responded anyway.
     */
    private static final Duration LONG_POLL_TIMEOUT = Duration.ofSeconds(30);

    private final TelegramConfig telegramConfig;
    private final PasswordResetService passwordResetService;
    private final TelegramNotifierService telegramNotifierService;
    private final RestClient restClient;

    /**
     * Flips to {@code false} in {@link #stop()} to end {@link #pollLoop()}'s loop condition;
     * {@code volatile} because it's written from the Spring-managed destroy thread and read from
     * {@link #pollThread}.
     */
    private volatile boolean running = true;

    /** The single background long-poll thread, started in {@link #start()}, joined implicitly
     * via {@link #stop()}'s interrupt (no explicit {@code join()} — see that method's Javadoc). */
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

    /**
     * Starts the background polling thread when the bean is constructed, unless Telegram isn't
     * configured (blank {@code TELEGRAM_BOT_TOKEN} — this app runs fine without Telegram set up,
     * e.g. a bare local dev setup). The thread is marked {@code daemon} so it can never by itself
     * keep the JVM alive if shutdown happens without {@link #stop()} running for some reason
     * (extra safety net on top of the {@code @PreDestroy} cleanup below — memory/resource-leak
     * prevention per the project's coding standard).
     */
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

    /**
     * Stops the background polling thread cleanly on application shutdown. Sets
     * {@link #running} to {@code false} first (so the loop condition in {@link #pollLoop} exits
     * on its own after the current iteration) and then interrupts the thread (so it doesn't sit
     * blocked for up to {@code LONG_POLL_TIMEOUT + 10s} inside the current long-poll HTTP call
     * waiting for it to return naturally). No explicit {@code join()}: the thread is a daemon
     * (see {@link #start()}), so there is nothing left to leak even if it takes a moment longer
     * to actually exit after being interrupted.
     */
    @PreDestroy
    void stop() {
        running = false;
        if (pollThread != null) {
            pollThread.interrupt();
        }
    }

    /**
     * The background thread's main loop: repeatedly long-polls Telegram's {@code getUpdates},
     * advances the {@code offset} cursor past every update seen (so Telegram won't redeliver
     * them on the next call — Telegram's own at-least-once delivery/acknowledgement mechanism),
     * and dispatches any callback-query updates to {@link #handleCallbackQuery}. On any error
     * (network failure, Telegram API error) — except when the loop is being intentionally
     * stopped — logs it and waits 5 seconds before retrying, so a transient Telegram outage
     * doesn't spin the thread in a tight failure loop.
     */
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

    /**
     * Handles one inline-button press from Telegram. Package-visible (not {@code private}) so
     * tests can call it directly instead of driving the whole poll loop.
     *
     * <p>Algorithm: ignore anything that isn't this bot's own reset-password button (a different
     * {@code callback_data} prefix, or none at all — defensive, in case the bot ever gains other
     * buttons in the future); reject the press outright if it isn't from the configured admin
     * chat ({@link #isFromTrustedAdmin} — logged and answered with a Telegram-side "Không có
     * quyền" alert, no state changed); otherwise extract the {@code requestId} from the callback
     * data (stripping {@link TelegramNotifierService#RESET_PASSWORD_CALLBACK_PREFIX}) and call
     * {@link PasswordResetService#resetPassword} exactly as the admin-only HTTP endpoint would.
     * On success, the original message is edited to show the new password
     * ({@link TelegramNotifierService#editMessageText}) and the button's spinner is dismissed
     * with a confirmation toast. On failure — most commonly the request already expired (24h
     * TTL) or was already resolved by an earlier press/HTTP call, since
     * {@code resetPassword} deletes the Redis key on success, so a double-press lands here too —
     * the spinner is dismissed with an alert instead, and nothing about the original message
     * changes.
     *
     * @param callbackQuery the Telegram {@code callback_query} update payload
     */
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
     *
     * @param callbackQuery the incoming callback, whose {@code from.id} is compared against the
     *                       configured admin chat id
     * @return {@code true} only if the callback has a sender and that sender's id matches
     *         {@code TELEGRAM_ADMIN_CHAT_ID} exactly; {@code false} for a missing sender or a
     *         non-numeric configured chat id (defensive — should not happen with valid config)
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

    /**
     * Sleeps for {@code duration}, restoring the thread's interrupt status instead of throwing
     * if interrupted (standard pattern for a background loop that must remain promptly
     * interruptible by {@link #stop()} even while "sleeping" between retries).
     *
     * @param duration how long to sleep
     */
    private static void sleepQuietly(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Root JSON shape of a Telegram {@code getUpdates} response.
     *
     * @param ok     Telegram's own success flag (not currently checked — a non-OK response
     *               without a body throws during deserialization/retrieval instead)
     * @param result the batch of updates since the requested {@code offset}, or {@code null}
     *               when there were none within the long-poll window
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramGetUpdatesResponse(boolean ok, List<TelegramUpdate> result) {
    }

    /**
     * One Telegram update. This app only cares about {@code callback_query} updates (inline
     * button presses); every other update type (e.g. plain messages) simply has a null
     * {@code callbackQuery} and is skipped by {@link #pollLoop}.
     *
     * @param updateId     monotonically increasing id; {@link #pollLoop} tracks the highest seen
     *                     + 1 as the next request's {@code offset}, telling Telegram this update
     *                     (and everything before it) has been consumed and won't be redelivered
     * @param callbackQuery the inline-button press payload, or {@code null} for non-callback updates
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramUpdate(@JsonProperty("update_id") long updateId,
                           @JsonProperty("callback_query") TelegramCallbackQuery callbackQuery) {
    }

    /**
     * An inline-keyboard button press.
     *
     * @param id      unique id of this callback query — must be echoed back in
     *                {@code answerCallbackQuery} to dismiss the button's loading spinner
     * @param from    the Telegram user who pressed the button, checked by
     *                {@link #isFromTrustedAdmin}
     * @param message the original message the button was attached to, whose {@code chat}/
     *                {@code messageId} are needed to edit it via {@code editMessageText}
     * @param data    the button's {@code callback_data}, e.g.
     *                {@code "reset_password:<requestId>"}
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramCallbackQuery(String id, TelegramUser from, TelegramMessage message, String data) {
    }

    /**
     * The Telegram user who triggered a callback query.
     *
     * @param id the user's numeric Telegram id, compared against {@code TELEGRAM_ADMIN_CHAT_ID}
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramUser(long id) {
    }

    /**
     * The message an inline button is attached to.
     *
     * @param messageId identifies the message for {@code editMessageText}
     * @param chat      the chat the message belongs to
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramMessage(@JsonProperty("message_id") long messageId, TelegramChat chat) {
    }

    /**
     * A Telegram chat.
     *
     * @param id the chat's numeric id, needed alongside {@code messageId} to address
     *           {@code editMessageText} at the right message
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TelegramChat(long id) {
    }
}
