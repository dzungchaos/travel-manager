package com.selfutil.travelmanager.trip.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Layer: dto/request. Body of {@code POST /api/v1/trips} (create-trip flow). The caller
 * (from their JWT) automatically becomes the trip's owner and first member — not part of
 * this request.
 *
 * @param name            trip name, required, max 200 chars
 * @param startDate       first day of the trip, required; not cross-validated against {@code endDate}
 * @param endDate         last day of the trip, required
 * @param defaultCurrency ISO 4217 currency code the trip's settlement will be computed in
 *                        (e.g. {@code VND}, {@code USD}); required, exactly 3 letters
 */
public record CreateTripRequest(
        @NotBlank @Size(max = 200) String name,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$", message = "Mã tiền tệ phải gồm 3 ký tự (VD: VND, USD)") String defaultCurrency) {
}
