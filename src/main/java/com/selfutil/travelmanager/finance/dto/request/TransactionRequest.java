package com.selfutil.travelmanager.finance.dto.request;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * DTO layer: request body for {@code POST}/{@code PUT /api/v1/finance/transactions}.
 *
 * @param kind       whether this entry is income or expense; required.
 * @param amount     the amount, always positive regardless of {@code kind} (the sign never
 *                   encodes "expense" — {@code kind} does); required, must be at least {@code
 *                   0.01}.
 * @param currency   currency code, e.g. {@code "VND"}, {@code "USD"}; required, non-blank, at
 *                   most 8 characters. Normalised to upper-case by {@code
 *                   TransactionService#apply}.
 * @param categoryId id of the category to file this entry under. Optional — an entry can stay
 *                   uncategorised. When set, it must resolve to a live category owned by the
 *                   caller whose kind matches {@code kind}, or the request is rejected (see
 *                   {@code TransactionService#apply}).
 * @param occurredAt when the money actually moved. Optional; the service defaults it to "now" so
 *                   quick entry needs no date picking.
 * @param note       free-text note; at most 500 characters, optional.
 */
public record TransactionRequest(
        @NotNull(message = "Loại giao dịch không được để trống")
        TransactionKind kind,

        @NotNull(message = "Số tiền không được để trống")
        @DecimalMin(value = "0.01", message = "Số tiền phải lớn hơn 0")
        BigDecimal amount,

        @NotBlank(message = "Đơn vị tiền tệ không được để trống")
        @Size(max = 8, message = "Đơn vị tiền tệ tối đa 8 ký tự")
        String currency,

        UUID categoryId,

        Instant occurredAt,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {
}
