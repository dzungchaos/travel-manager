package com.selfutil.travelmanager.finance.controller;

import com.selfutil.travelmanager.finance.dto.request.SyncRequest;
import com.selfutil.travelmanager.finance.dto.response.SyncResponse;
import com.selfutil.travelmanager.finance.service.SyncService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.selfutil.travelmanager.finance.util.AuthUtils.currentUserId;

/**
 * Controller layer: the single offline-sync round-trip endpoint, {@code POST
 * /api/v1/finance/sync}, behind the Gateway and requiring {@code Authorization: Bearer
 * <access_token>}.
 *
 * <p><b>Which client calls this:</b> only {@code mobile-app}'s {@code financeSyncService}, and
 * only for its offline queue — never {@code web-app}, which is not offline-first and always uses
 * the plain CRUD endpoints on {@link CategoryController}/{@link TransactionController} instead
 * (see this repo's {@code README.md} and {@code docs/ARCHITECTURE.md} §16.3 for why). On the
 * device, this is triggered automatically (not by a specific user tap) whenever connectivity
 * returns ({@code NetInfo}: offline → online), the app returns to the foreground ({@code
 * AppState}), or the user pulls to refresh — see {@code docs/ARCHITECTURE.md} §16.1 for the full
 * sequence diagram.
 */
@RestController
@RequestMapping("/api/v1/finance/sync")
public class SyncController {

    private final SyncService syncService;

    /** @param syncService delegate holding the merge/delta-pull algorithm. */
    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    /**
     * {@code POST /api/v1/finance/sync} — pushes every category/transaction change the device
     * made while offline, merges them with last-write-wins, and returns everything the account
     * has changed since the device's last successful sync (including the server's resulting
     * version of any pushed row that lost a conflict). See {@link SyncService#sync} for the full
     * algorithm.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @param request        {@code {lastSyncedAt, categories[], transactions[]}} — {@code
     *                       lastSyncedAt} is {@code null} on a device's first-ever sync (meaning
     *                       "send me everything"); each pushed change carries its id and full
     *                       current state, not a diff.
     * @return 200 with {@code {syncedAt, categories[], transactions[]}} — the client must persist
     * {@code syncedAt} verbatim and send it back as {@code lastSyncedAt} on the next sync.
     * @throws org.springframework.web.bind.MethodArgumentNotValidException if the request body
     *          fails field validation (e.g. a change missing its {@code id} or {@code
     *          updatedAt}); mapped to HTTP 400 by {@code GlobalExceptionHandler}.
     * @throws IllegalArgumentException if the combined number of pushed changes exceeds {@link
     *          SyncService#MAX_CHANGES_PER_REQUEST}; mapped to HTTP 400.
     */
    @PostMapping
    public ResponseEntity<SyncResponse> sync(Authentication authentication,
                                               @Valid @RequestBody SyncRequest request) {
        return ResponseEntity.ok(syncService.sync(currentUserId(authentication), request));
    }
}
