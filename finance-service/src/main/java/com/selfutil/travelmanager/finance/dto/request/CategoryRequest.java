package com.selfutil.travelmanager.finance.dto.request;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO layer: request body for {@code POST}/{@code PUT /api/v1/finance/categories}.
 *
 * @param name display name for the category; required, non-blank, at most 100 characters.
 * @param kind whether this category is for income or expense entries; required. Fixed for the
 *             lifetime of the category — a {@link com.selfutil.travelmanager.finance.entity.MoneyTransaction}
 *             may only reference a category whose kind matches its own (see {@code
 *             CategoryService#isUsableCategory}).
 * @param icon opaque icon identifier the client understands (a MaterialCommunityIcons name); at
 *             most 64 characters. Optional — {@code null} simply means "no icon picked".
 */
public record CategoryRequest(
        @NotBlank(message = "Tên danh mục không được để trống")
        @Size(max = 100, message = "Tên danh mục tối đa 100 ký tự")
        String name,

        @NotNull(message = "Loại danh mục không được để trống")
        TransactionKind kind,

        @Size(max = 64, message = "Tên icon tối đa 64 ký tự")
        String icon) {
}
