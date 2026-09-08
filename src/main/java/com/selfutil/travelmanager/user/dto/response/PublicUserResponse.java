package com.selfutil.travelmanager.user.dto.response;

/**
 * Response body (layer: dto) for {@link com.selfutil.travelmanager.user.controller.PublicUserController}
 * — the minimal public profile any authenticated caller may see for <em>any</em> other user, not
 * just friends. Deliberately excludes phone number and any other sensitive field, since the
 * caller does not need to already know or be friends with the target to request this (contrast
 * with {@link FriendResponse}, which does include phone number because both sides already know
 * it through the friend-request flow).
 *
 * @param id          the target user's id
 * @param displayName the target user's display name
 * @param avatarUrl   the target user's avatar URL, or {@code null} if unset
 */
public record PublicUserResponse(Long id, String displayName, String avatarUrl) {
}
