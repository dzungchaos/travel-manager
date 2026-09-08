package com.selfutil.travelmanager.user.entity;

/**
 * State of a {@link Friendship} row. There is no {@code REJECTED} or {@code REMOVED} value —
 * rejecting a pending request ({@code FriendService.rejectRequest}) or unfriending
 * ({@code FriendService.unfriend}) deletes the row outright, so a past rejection/unfriend leaves
 * no trace and the same pair of users can freely send a new request afterward.
 */
public enum FriendshipStatus {
    /** Request sent by {@code userId} to {@code friendId}, awaiting the target's decision. */
    PENDING,
    /** Both users have confirmed the friendship; either side can now unfriend or be found via
     * friend search/listing. */
    ACCEPTED
}
