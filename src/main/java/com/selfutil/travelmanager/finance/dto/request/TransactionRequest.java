package com.selfutil.travelmanager.finance.dto.request;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionRequest(
        @NotNull(message = "Loại giao dịch không được để trống")
        TransactionKind kind,

        @NotNull(message = "Số tiền không được để trống")
        @DecimalMin(value = "0.01", message = "Số tiền phải lớn hơn 0")
        BigDecimal amount,

        @NotBlank(message = "Đơn vị tiền tệ không được để trống")
        @Size(max = 8, message = "Đơn vị tiền tệ tối đa 8 ký tự")
        String currency,

        /** Optional — an entry can stay uncategorised. */
        UUID categoryId,

        /** Optional; the service defaults it to "now" so quick entry needs no date picking. */
        Instant occurredAt,

        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {
}
