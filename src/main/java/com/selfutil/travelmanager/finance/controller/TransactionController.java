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

@RestController
@RequestMapping("/api/v1/finance/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    /** Every filter is optional; omitting all of them returns the user's full history. */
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

    @PostMapping
    public ResponseEntity<TransactionResponse> create(Authentication authentication,
                                                        @Valid @RequestBody TransactionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(transactionService.create(currentUserId(authentication), request));
    }

    @PutMapping("/{transactionId}")
    public ResponseEntity<TransactionResponse> update(Authentication authentication,
                                                        @PathVariable UUID transactionId,
                                                        @Valid @RequestBody TransactionRequest request) {
        return ResponseEntity.ok(transactionService.update(currentUserId(authentication), transactionId, request));
    }

    @DeleteMapping("/{transactionId}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable UUID transactionId) {
        transactionService.delete(currentUserId(authentication), transactionId);
        return ResponseEntity.noContent().build();
    }
}
