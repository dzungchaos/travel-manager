package com.selfutil.travelmanager.trip.controller;

import com.selfutil.travelmanager.trip.dto.response.SettlementResponse;
import com.selfutil.travelmanager.trip.service.SettlementService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.selfutil.travelmanager.trip.util.AuthUtils.currentUserId;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/settlement")
public class SettlementController {

    private final SettlementService settlementService;

    public SettlementController(SettlementService settlementService) {
        this.settlementService = settlementService;
    }

    @GetMapping
    public ResponseEntity<SettlementResponse> getSettlement(Authentication authentication,
                                                              @PathVariable Long tripId,
                                                              @RequestHeader(HttpHeaders.AUTHORIZATION) String bearerToken) {
        return ResponseEntity.ok(settlementService.settle(tripId, currentUserId(authentication), bearerToken));
    }
}
