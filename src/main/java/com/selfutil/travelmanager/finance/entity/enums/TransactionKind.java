package com.selfutil.travelmanager.finance.entity.enums;

/** Whether money came in or went out. Categories carry the same kind so an expense category
 * can never be picked for an income entry (validated in the service layer). */
public enum TransactionKind {
    INCOME,
    EXPENSE
}
