package com.selfutil.travelmanager.user.exception;

/**
 * Invalid friendship state transition (e.g. self-friending, duplicate request, already friends).
 */
public class FriendshipException extends RuntimeException {
    public FriendshipException(String message) {
        super(message);
    }
}
