package com.selfutil.travelmanager.finance.dto.request;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @NotBlank(message = "Tên danh mục không được để trống")
        @Size(max = 100, message = "Tên danh mục tối đa 100 ký tự")
        String name,

        @NotNull(message = "Loại danh mục không được để trống")
        TransactionKind kind,

        @Size(max = 64, message = "Tên icon tối đa 64 ký tự")
        String icon) {
}
