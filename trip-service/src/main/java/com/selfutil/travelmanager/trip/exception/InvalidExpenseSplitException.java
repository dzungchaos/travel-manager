package com.selfutil.travelmanager.trip.exception;

/**
 * Layer: exception. Thrown by {@code ExpenseService} when an expense's split data is
 * invalid — either the custom {@code splits[].amount} sum doesn't match the expense's
 * total, or a referenced user (payer, split participant) isn't a current trip member, or
 * there are no participants to split an equal split among. Mapped to {@code 400} by
 * {@code GlobalExceptionHandler}.
 */
public class InvalidExpenseSplitException extends RuntimeException {
    public InvalidExpenseSplitException(String message) {
        super(message);
    }
}
