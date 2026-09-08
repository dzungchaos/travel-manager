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

/**
 * Controller layer: server-computed statistics under {@code /api/v1/finance/summary}, behind the
 * Gateway and requiring {@code Authorization: Bearer <access_token>}.
 *
 * <p><b>Which client calls this:</b> {@code web-app}'s statistics tab calls this endpoint
 * directly every time it renders, rather than recomputing totals in JS — it does not need to
 * work offline, so there is no reason to duplicate the grouping/percentage logic client-side.
 * {@code mobile-app}, by contrast, computes its own statistics screen locally against its SQLite
 * copy using the same rules ({@code summarise} run on-device) because it must keep working with
 * no network; it does not call this endpoint for its normal statistics screen. See this repo's
 * {@code README.md} for why that duplication between mobile and this endpoint is an accepted
 * trade-off.
 */
@RestController
@RequestMapping("/api/v1/finance/summary")
public class SummaryController {

    private final SummaryService summaryService;

    /** @param summaryService delegate holding all aggregation logic. */
    public SummaryController(SummaryService summaryService) {
        this.summaryService = summaryService;
    }

    /**
     * {@code GET /api/v1/finance/summary?from=&to=} — totals and category breakdown for a
     * period. Called when the statistics screen loads or its period selector changes. {@code
     * from}/{@code to} are optional so the caller can ask for "all time"; the web-app normally
     * passes a month boundary it computed in the browser's own timezone.
     *
     * @param authentication injected by Spring Security; carries the JWT subject as the user id.
     * @param from           ISO-8601 instant, inclusive lower bound on {@code occurredAt}; omit
     *                       for "since the beginning".
     * @param to             ISO-8601 instant, inclusive upper bound on {@code occurredAt}; omit
     *                       for "until now".
     * @return 200 with per-currency income/expense/net totals and a per-category breakdown with
     * percentages.
     */
    @GetMapping
    public ResponseEntity<SummaryResponse> summary(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return ResponseEntity.ok(summaryService.summarise(currentUserId(authentication), from, to));
    }
}
