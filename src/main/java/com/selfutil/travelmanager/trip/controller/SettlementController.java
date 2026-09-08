package com.selfutil.travelmanager.trip.controller;

import com.selfutil.travelmanager.trip.dto.request.ConfirmSettlementPaymentRequest;
import com.selfutil.travelmanager.trip.dto.response.SettlementResponse;
import com.selfutil.travelmanager.trip.service.SettlementService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.selfutil.travelmanager.trip.util.AuthUtils.currentUserId;

/**
 * Layer: controller ({@code /api/v1/trips/{tripId}/settlement}). Settlement viewing and
 * payment confirmation — both delegate to {@link SettlementService} (see that class's
 * Javadoc for the full netting algorithm and payment-confirmation design). Requires a valid JWT.
 */
@RestController
@RequestMapping("/api/v1/trips/{tripId}/settlement")
public class SettlementController {

    private final SettlementService settlementService;

    public SettlementController(SettlementService settlementService) {
        this.settlementService = settlementService;
    }

    /**
     * {@code GET /api/v1/trips/{tripId}/settlement} — the current minimized debt list.
     * Called from SettlementSummary in web-app's TripDetailPage "Công nợ" tab /
     * mobile-app's SettlementScreen, whenever that view is opened.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip to settle
     * @param bearerToken    raw {@code Authorization} header, forwarded to user-service for display names
     * @return {@code 200} with the {@link SettlementResponse};
     *         {@code 404} if the trip doesn't exist or the caller isn't a member
     */
    @GetMapping
    public ResponseEntity<SettlementResponse> getSettlement(Authentication authentication,
                                                              @PathVariable Long tripId,
                                                              @RequestHeader(HttpHeaders.AUTHORIZATION) String bearerToken) {
        return ResponseEntity.ok(settlementService.settle(tripId, currentUserId(authentication), bearerToken));
    }

    /**
     * {@code POST /api/v1/trips/{tripId}/settlement/payments} — confirms a payment received
     * by the caller — only the creditor may confirm (the caller's own id is always used as
     * the payment recipient, never taken from the request body). Called from the "Đã nhận"
     * button (per-transaction) or "Xác nhận đã nhận tất cả" button (bulk, shown when there
     * are 2+ debts owed to the caller) on SettlementSummary in web-app / SettlementScreen in
     * mobile-app — both only rendered for transactions where the current user is the {@code toUserId}.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip whose debt is being confirmed paid
     * @param request        {@code {fromUserId?}} — omitted or {@code fromUserId} omitted
     *                       confirms every debt owed to the caller in this trip; the request
     *                       body itself may be entirely absent
     * @param bearerToken    raw {@code Authorization} header, forwarded to user-service for
     *                       the recomputed response's display names
     * @return {@code 200} with the settlement recomputed after applying the payment(s), so
     *         the client can update its UI without a follow-up {@code GET};
     *         {@code 404} if the trip doesn't exist or the caller isn't a member;
     *         {@code 400} if there is no matching outstanding debt to confirm
     */
    @PostMapping("/payments")
    public ResponseEntity<SettlementResponse> confirmPayment(Authentication authentication,
                                                               @PathVariable Long tripId,
                                                               @RequestBody(required = false) ConfirmSettlementPaymentRequest request,
                                                               @RequestHeader(HttpHeaders.AUTHORIZATION) String bearerToken) {
        Long fromUserId = request != null ? request.fromUserId() : null;
        return ResponseEntity.ok(
                settlementService.confirmPayment(tripId, currentUserId(authentication), fromUserId, bearerToken));
    }
}
