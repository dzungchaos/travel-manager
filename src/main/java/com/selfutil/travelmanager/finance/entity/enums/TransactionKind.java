package com.selfutil.travelmanager.finance.entity.enums;

/**
 * Whether money came in or went out. Shared by {@link
 * com.selfutil.travelmanager.finance.entity.MoneyTransaction} (what kind of entry this is) and
 * {@link com.selfutil.travelmanager.finance.entity.Category} (what kind of entry the category may
 * be used for), so an expense category can never be picked for an income entry — validated in
 * {@code CategoryService#isUsableCategory}, called from {@code TransactionService#apply}.
 */
public enum TransactionKind {
    /** Money received (salary, gift, other income). */
    INCOME,
    /** Money spent. */
    EXPENSE
}
