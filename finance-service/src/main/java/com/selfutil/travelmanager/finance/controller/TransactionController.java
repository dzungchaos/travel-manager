package com.selfutil.travelmanager.finance.controller;

import com.selfutil.travelmanager.finance.dto.request.TransactionRequest;
import com.selfutil.travelmanager.finance.dto.response.TransactionResponse;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import com.selfutil.travelmanager.finance.service.TransactionService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.selfutil.travelmanager.finance.util.AuthUtils.currentUserId;

/**
 * Controller layer: plain CRUD and filtered search for transactions under {@code
 * /api/v1/finance/transactions}, all behind the Gateway and requiring {@code Authorization:
 * Bearer <access_token>}.
 *
 * <p><b>Which client calls this vs. {@code /sync}:</b> {@code web-app}'s transaction list and
 * entry form (not offline-first) call these endpoints directly, and so does {@code mobile-app}
 * whenever it is online and the user is editing a transaction interactively. What {@code
 * mobile-app} does <b>not</b> do is route its *offline* queue through here — a transaction
 * created or edited while the phone had no network is queued locally and only reaches the server
 * later, batched, through {@code SyncController}'s {@code POST /sync}. See this repo's {@code
 * README.md} §"Cơ chế đồng bộ offline" for the full rationale.
 */
@RestController
@RequestMapping("/api/v1/finance/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    /** @param transactionService delegate holding all transaction business logic. */
    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    /**
     * {@code GET /api/v1/finance/transactions?from=&to=&kind=&categoryId=} — filtered, sorted
     * list of the caller's transactions. Called when the transaction list screen loads or its
     * filter controls change. Every filter is optional; omitting all of them returns the user's
     * full history.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @param from           ISO-8601 instant, inclusive lower bound on {@code occurredAt};
     *                       omit for no lower bound.
     * @param to             ISO-8601 instant, inclusive upper bound on {@code occurredAt}; omit
     *                       for no upper bound.
     * @param kind           {@code INCOME} or {@code EXPENSE}; omit for both.
     * @param categoryId     restrict to one category; omit for all categories.
     * @return 200 with matching transactions, newest {@code occurredAt} first.
     */
    @GetMapping
    public ResponseEntity<List<TransactionResponse>> search(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) TransactionKind kind,
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(
                transactionService.search(currentUserId(authentication), from, to, kind, categoryId));
    }

    /**
     * {@code POST /api/v1/finance/transactions} — creates a transaction. Called when the user
     * submits the "new income/expense" form.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @param request        {@code {kind, amount, currency, categoryId?, occurredAt?, note?}};
     *                       {@code kind}, {@code amount} (&gt; 0), and {@code currency} required;
     *                       {@code occurredAt} defaults to "now" if omitted.
     * @return 201 with the created transaction.
     * @throws com.selfutil.travelmanager.finance.exception.InvalidTransactionException if {@code
     *          categoryId} is set but is not a usable category for {@code kind} (wrong owner,
     *          deleted, or kind mismatch — e.g. an expense filed under an income category);
     *          mapped to HTTP 400.
     * @throws org.springframework.web.bind.MethodArgumentNotValidException if the request body
     *          fails field validation (e.g. missing {@code kind}, non-positive {@code amount});
     *          mapped to HTTP 400.
     */
    @PostMapping
    public ResponseEntity<TransactionResponse> create(Authentication authentication,
                                                        @Valid @RequestBody TransactionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(transactionService.create(currentUserId(authentication), request));
    }

    /**
     * {@code PUT /api/v1/finance/transactions/{transactionId}} — updates a transaction. Called
     * when the user submits an edit to an existing income/expense entry.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @param transactionId  id of the transaction to update.
     * @param request        the new {@code {kind, amount, currency, categoryId?, occurredAt?,
     *                       note?}}.
     * @return 200 with the updated transaction.
     * @throws com.selfutil.travelmanager.finance.exception.TransactionNotFoundException if the
     *          transaction does not exist, does not belong to the caller, or is already deleted;
     *          mapped to HTTP 404.
     * @throws com.selfutil.travelmanager.finance.exception.InvalidTransactionException if {@code
     *          categoryId} is set but is not usable for {@code kind}; mapped to HTTP 400.
     * @throws org.springframework.web.bind.MethodArgumentNotValidException if the request body
     *          fails field validation; mapped to HTTP 400.
     */
    @PutMapping("/{transactionId}")
    public ResponseEntity<TransactionResponse> update(Authentication authentication,
                                                        @PathVariable UUID transactionId,
                                                        @Valid @RequestBody TransactionRequest request) {
        return ResponseEntity.ok(transactionService.update(currentUserId(authentication), transactionId, request));
    }

    /**
     * {@code DELETE /api/v1/finance/transactions/{transactionId}} — soft-deletes a transaction.
     * Called when the user confirms deleting an income/expense entry. The row is kept
     * (soft-deleted) rather than removed so the deletion can be replayed to the user's other
     * devices on their next sync pull.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @param transactionId  id of the transaction to delete.
     * @return 204 with no body.
     * @throws com.selfutil.travelmanager.finance.exception.TransactionNotFoundException if the
     *          transaction does not exist, does not belong to the caller, or is already deleted;
     *          mapped to HTTP 404.
     */
    @DeleteMapping("/{transactionId}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable UUID transactionId) {
        transactionService.delete(currentUserId(authentication), transactionId);
        return ResponseEntity.noContent().build();
    }
}
