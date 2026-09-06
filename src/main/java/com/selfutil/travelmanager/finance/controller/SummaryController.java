package com.selfutil.travelmanager.finance.controller;

import com.selfutil.travelmanager.finance.dto.response.SummaryResponse;
import com.selfutil.travelmanager.finance.service.SummaryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

import static com.selfutil.travelmanager.finance.util.AuthUtils.currentUserId;

@RestController
@RequestMapping("/api/v1/finance/summary")
public class SummaryController {

    private final SummaryService summaryService;

    public SummaryController(SummaryService summaryService) {
        this.summaryService = summaryService;
    }

    /** `from`/`to` are optional so the caller can ask for "all time"; the mobile client normally
     * passes a month boundary it computed in the device's own timezone. */
    @GetMapping
    public ResponseEntity<SummaryResponse> summary(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(summaryService.summarise(currentUserId(authentication), from, to));
    }
}
