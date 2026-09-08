package com.selfutil.travelmanager.user.controller;

import com.selfutil.travelmanager.user.dto.request.FriendRequestDto;
import com.selfutil.travelmanager.user.dto.response.FriendResponse;
import com.selfutil.travelmanager.user.security.AuthenticatedUserId;
import com.selfutil.travelmanager.user.service.FriendService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller (layer: controller) for the friends feature — send/accept/reject friend
 * requests, list accepted friends, search within them, and unfriend. Requires JWT (see
 * {@code SecurityConfig}); the caller's id always comes from the token via
 * {@link AuthenticatedUserId}, never from a request parameter.
 *
 * <p>The friends list this controller exposes is also what {@code trip-service} relies on
 * (indirectly, via {@link FriendService}) when a user adds trip members — see
 * {@code docs/CLAUDE.md} §6.2.
 */
@RestController
@RequestMapping("/api/v1/friends")
public class FriendController {

    private final FriendService friendService;

    public FriendController(FriendService friendService) {
        this.friendService = friendService;
    }

    /**
     * {@code GET /api/v1/friends} — list of friends whose friendship is already accepted.
     *
     * <p>Called when: the "Bạn bè" (friends) screen loads.
     *
     * @param authentication injected by Spring Security from the validated access token
     * @return {@code 200} with a list of {@link FriendResponse} (status always {@code ACCEPTED})
     */
    @GetMapping
    public ResponseEntity<List<FriendResponse>> listFriends(Authentication authentication) {
        return ResponseEntity.ok(friendService.listFriends(AuthenticatedUserId.resolve(authentication)));
    }

    /**
     * {@code GET /api/v1/friends/search?name=} — filters the caller's existing accepted friends
     * by a case-insensitive substring match on display name. Distinct from
     * {@code GET /api/v1/users/search?phone=} (in {@link PublicUserController}), which looks up
     * a stranger by exact phone number in order to send them a new request.
     *
     * <p>Called when: user types into the member picker while adding trip members (trip-service
     * flow) or the friends screen's own search box.
     *
     * @param authentication injected by Spring Security from the validated access token
     * @param name           substring to match against display name; {@code null}/blank matches
     *                        everyone (equivalent to {@link #listFriends})
     * @return {@code 200} with the filtered list of {@link FriendResponse}
     */
    @GetMapping("/search")
    public ResponseEntity<List<FriendResponse>> searchFriends(Authentication authentication,
                                                                @RequestParam(name = "name", required = false) String name) {
        return ResponseEntity.ok(friendService.searchFriends(AuthenticatedUserId.resolve(authentication), name));
    }

    /**
     * {@code GET /api/v1/friends/requests} — pending friend requests sent <em>to</em> the caller
     * (i.e. the caller is the {@code friendId} side, still needing to accept/reject).
     *
     * <p>Called when: the "Lời mời kết bạn" (friend requests) screen/tab loads, or a badge count
     * is refreshed.
     *
     * @param authentication injected by Spring Security from the validated access token
     * @return {@code 200} with a list of {@link FriendResponse} (status always {@code PENDING})
     */
    @GetMapping("/requests")
    public ResponseEntity<List<FriendResponse>> listPendingRequests(Authentication authentication) {
        return ResponseEntity.ok(friendService.listPendingRequests(AuthenticatedUserId.resolve(authentication)));
    }

    /**
     * {@code POST /api/v1/friends/requests} — send a new friend request, identifying the target
     * by phone number (preferred, exact match) or display name (only usable when it uniquely
     * resolves to one user).
     *
     * <p>Called when: user searches for someone (typically via
     * {@code GET /api/v1/users/search?phone=}) and taps "Gửi lời mời kết bạn" (send friend
     * request) on the friends screen.
     *
     * @param authentication injected by Spring Security from the validated access token
     * @param request        target identified by {@code phoneNumber} or {@code displayName}
     *                        (see {@link FriendRequestDto})
     * @return {@code 201} with the created {@link FriendResponse} (status {@code PENDING})
     * @throws com.selfutil.travelmanager.user.exception.UserNotFoundException mapped to
     *         {@code 404} when the target does not exist
     * @throws com.selfutil.travelmanager.user.exception.FriendshipException mapped to
     *         {@code 409} for self-request, an already-pending/accepted relationship in either
     *         direction
     * @throws IllegalArgumentException mapped to {@code 400} when neither identifier is
     *         provided, or {@code displayName} matches more than one user
     */
    @PostMapping("/requests")
    public ResponseEntity<FriendResponse> sendRequest(Authentication authentication,
                                                        @Valid @RequestBody FriendRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(friendService.sendRequest(AuthenticatedUserId.resolve(authentication), request));
    }

    /**
     * {@code PUT /api/v1/friends/requests/{id}/accept} — accept a pending incoming request.
     *
     * <p>Called when: user taps "Chấp nhận" (accept) on an entry in the friend requests screen.
     *
     * @param authentication injected by Spring Security from the validated access token
     * @param id             the {@code friendshipId} of the pending request
     * @return {@code 200} with the updated {@link FriendResponse} (status now {@code ACCEPTED})
     * @throws com.selfutil.travelmanager.user.exception.FriendRequestNotFoundException mapped to
     *         {@code 404} when there is no pending request with this id addressed to the caller
     */
    @PutMapping("/requests/{id}/accept")
    public ResponseEntity<FriendResponse> acceptRequest(Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(friendService.acceptRequest(AuthenticatedUserId.resolve(authentication), id));
    }

    /**
     * {@code PUT /api/v1/friends/requests/{id}/reject} — reject (delete) a pending incoming
     * request; the sender may send a new request again afterward since no row is left behind.
     *
     * <p>Called when: user taps "Từ chối" (reject) on an entry in the friend requests screen.
     *
     * @param authentication injected by Spring Security from the validated access token
     * @param id             the {@code friendshipId} of the pending request
     * @return {@code 204} with no body on success
     * @throws com.selfutil.travelmanager.user.exception.FriendRequestNotFoundException mapped to
     *         {@code 404} when there is no pending request with this id addressed to the caller
     */
    @PutMapping("/requests/{id}/reject")
    public ResponseEntity<Void> rejectRequest(Authentication authentication, @PathVariable Long id) {
        friendService.rejectRequest(AuthenticatedUserId.resolve(authentication), id);
        return ResponseEntity.noContent().build();
    }

    /**
     * {@code DELETE /api/v1/friends/{id}} — remove an existing accepted friendship. Either side
     * of the friendship may call this with the same {@code friendshipId}.
     *
     * <p>Called when: user taps "Hủy kết bạn" (unfriend) on an entry in the friends screen.
     *
     * @param authentication injected by Spring Security from the validated access token
     * @param id             the {@code friendshipId} of the accepted friendship
     * @return {@code 204} with no body on success
     * @throws com.selfutil.travelmanager.user.exception.FriendRequestNotFoundException mapped to
     *         {@code 404} when there is no accepted friendship with this id involving the caller
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> unfriend(Authentication authentication, @PathVariable Long id) {
        friendService.unfriend(AuthenticatedUserId.resolve(authentication), id);
        return ResponseEntity.noContent().build();
    }
}
