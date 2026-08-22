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

    @PostMapping
    public ResponseEntity<ExpenseResponse> createExpense(Authentication authentication,
                                                           @PathVariable Long tripId,
                                                           @Valid @RequestBody CreateExpenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(expenseService.createExpense(tripId, currentUserId(authentication), request));
    }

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
     * Excel export (docs/API.md "Export"). Google Sheets export — for when the user
     * supplies a Drive folder link instead of downloading a file — is a deferred
     * follow-up pending a Google Cloud service account (see trip-service/CLAUDE.md).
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
