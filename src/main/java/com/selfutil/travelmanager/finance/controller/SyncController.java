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

/** Single endpoint for the offline sync round-trip — push local changes, pull remote ones. */
@RestController
@RequestMapping("/api/v1/finance/sync")
public class SyncController {

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    @PostMapping
    public ResponseEntity<SyncResponse> sync(Authentication authentication,
                                               @Valid @RequestBody SyncRequest request) {
        return ResponseEntity.ok(syncService.sync(currentUserId(authentication), request));
    }
}
