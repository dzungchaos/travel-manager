package com.selfutil.travelmanager.user.dto.response;

import com.selfutil.travelmanager.user.entity.FriendshipStatus;

public record FriendResponse(
        Long friendshipId,
        Long userId,
        String displayName,
        String phoneNumber,
        FriendshipStatus status) {
}
