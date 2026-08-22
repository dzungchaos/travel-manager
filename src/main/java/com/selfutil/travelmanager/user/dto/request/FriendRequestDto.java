package com.selfutil.travelmanager.user.dto.request;

/**
 * Target of a new friend request — identify by phoneNumber (unique) or displayName.
 * At least one must be provided; phoneNumber takes precedence if both are given.
 */
public record FriendRequestDto(String phoneNumber, String displayName) {
}
