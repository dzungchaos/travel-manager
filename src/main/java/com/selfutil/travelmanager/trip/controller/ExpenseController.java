package com.selfutil.travelmanager.trip.controller;

import com.selfutil.travelmanager.trip.dto.request.CreateExpenseRequest;
import com.selfutil.travelmanager.trip.dto.response.ExpenseResponse;
import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import com.selfutil.travelmanager.trip.service.ExpenseExportService;
import com.selfutil.travelmanager.trip.service.ExpenseService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

import static com.selfutil.travelmanager.trip.util.AuthUtils.currentUserId;

/**
 * Layer: controller ({@code /api/v1/trips/{tripId}/expenses}). Expense creation/listing
 * (delegating to {@link ExpenseService}) and the Excel export endpoint (delegating to
 * {@link ExpenseExportService}). Requires a valid JWT (see {@code SecurityConfig}).
 */
@RestController
@RequestMapping("/api/v1/trips/{tripId}/expenses")
public class ExpenseController {

    private static final MediaType XLSX_MEDIA_TYPE =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ExpenseService expenseService;
    private final ExpenseExportService expenseExportService;

    public ExpenseController(ExpenseService expenseService, ExpenseExportService expenseExportService) {
        this.expenseService = expenseService;
        this.expenseExportService = expenseExportService;
    }

    /**
     * {@code POST /api/v1/trips/{tripId}/expenses} — logs an expense, with category
     * auto-suggestion, custom/equal splitting, and optional place linking (see
     * {@link ExpenseService#createExpense} for the full fallback rules). Called from
     * ExpenseForm in web-app's TripDetailPage "Chi tiêu" tab / mobile-app's ExpenseFormScreen,
     * when the user submits the "add expense" form.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip to log the expense against
     * @param request        expense details — see {@link CreateExpenseRequest}
     * @return {@code 201} with the created {@link ExpenseResponse};
     *         {@code 404} if the trip doesn't exist or the caller isn't a member;
     *         {@code 400} if the payer/a split participant isn't a trip member, or custom
     *         splits don't sum to the expense amount
     */
    @PostMapping
    public ResponseEntity<ExpenseResponse> createExpense(Authentication authentication,
                                                           @PathVariable Long tripId,
                                                           @Valid @RequestBody CreateExpenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(expenseService.createExpense(tripId, currentUserId(authentication), request));
    }

    /**
     * {@code GET /api/v1/trips/{tripId}/expenses?category=&fromDate=&toDate=} — lists
     * expenses, filtered by category and/or spent-date range. Called from ExpenseList +
     * ExpenseFilterBar in web-app's "Chi tiêu" tab / mobile-app's ExpenseListScreen, on load
     * and whenever a filter changes.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip whose expenses to list
     * @param category       filter to one of the 6 category values, optional
     * @param fromDate       inclusive lower bound on {@code spentAt} (ISO-8601 datetime), optional
     * @param toDate         inclusive upper bound on {@code spentAt} (ISO-8601 datetime), optional
     * @return {@code 200} with the matching {@link ExpenseResponse} list, newest first;
     *         {@code 404} if the trip doesn't exist or the caller isn't a member
     */
    @GetMapping
    public ResponseEntity<List<ExpenseResponse>> filter(
            Authentication authentication,
            @PathVariable Long tripId,
            @RequestParam(required = false) ExpenseCategory category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate) {
        return ResponseEntity.ok(
                expenseService.filter(tripId, currentUserId(authentication), category, fromDate, toDate));
    }

    /**
     * {@code GET /api/v1/trips/{tripId}/expenses/export} — downloads a two-sheet Excel
     * (.xlsx) file of the trip's expenses and settlement (see
     * {@link ExpenseExportService#exportExcel}). Called from the "Xuất Excel" button in
     * web-app's TripDetailPage "Chi tiêu" tab (downloaded via a Blob + {@code <a download>})
     * and mobile-app's ExpenseListScreen (saved via {@code expo-file-system} then shared via
     * {@code expo-sharing}, since React Native has no browser-style "download").
     *
     * <p>Google Sheets export — for when the user supplies a Drive folder link instead of
     * downloading a file — is a deferred follow-up pending a Google Cloud service account
     * (see trip-service/CLAUDE.md §7.2).
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip to export
     * @param bearerToken    raw {@code Authorization} header, forwarded to user-service for display names
     * @return {@code 200} with the {@code .xlsx} bytes as the body, {@code Content-Disposition: attachment}
     *         and filename {@code chi-tieu-chuyen-di-<tripId>.xlsx};
     *         {@code 404} if the trip doesn't exist or the caller isn't a member
     */
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(Authentication authentication,
                                                @PathVariable Long tripId,
                                                @RequestHeader(HttpHeaders.AUTHORIZATION) String bearerToken) {
        byte[] content = expenseExportService.exportExcel(tripId, currentUserId(authentication), bearerToken);
        return ResponseEntity.ok()
                .contentType(XLSX_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"chi-tieu-chuyen-di-%d.xlsx\"".formatted(tripId))
                .body(content);
    }
}
