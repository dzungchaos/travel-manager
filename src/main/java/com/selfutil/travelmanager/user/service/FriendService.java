package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.dto.request.FriendRequestDto;
import com.selfutil.travelmanager.user.dto.response.FriendResponse;
import com.selfutil.travelmanager.user.entity.Friendship;
import com.selfutil.travelmanager.user.entity.FriendshipStatus;
import com.selfutil.travelmanager.user.entity.User;
import com.selfutil.travelmanager.user.exception.FriendRequestNotFoundException;
import com.selfutil.travelmanager.user.exception.FriendshipException;
import com.selfutil.travelmanager.user.exception.UserNotFoundException;
import com.selfutil.travelmanager.user.repository.FriendshipRepository;
import com.selfutil.travelmanager.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Business-logic service (layer: service) for the friends feature: send/accept/reject requests,
 * list/search accepted friends, and unfriend. Backs
 * {@link com.selfutil.travelmanager.user.controller.FriendController}.
 *
 * <p>Every {@link Friendship} row is directed ({@code userId} = requester, {@code friendId} =
 * target) even after acceptance — see {@link Friendship}'s Javadoc — so most methods here need
 * to figure out "which side is the caller" before deciding what's allowed or what to return.
 */
@Service
public class FriendService {

    private final FriendshipRepository friendshipRepository;
    private final UserRepository userRepository;

    public FriendService(FriendshipRepository friendshipRepository, UserRepository userRepository) {
        this.friendshipRepository = friendshipRepository;
        this.userRepository = userRepository;
    }

    /**
     * Sends a new friend request. Called by {@code FriendController.sendRequest} on
     * {@code POST /api/v1/friends/requests}.
     *
     * <p>Algorithm: resolve the target user from the request (phone number or display name, see
     * {@link #resolveTarget}); reject self-requests; then check for an existing relationship in
     * <em>both</em> directions — {@code currentUserId → target} (an earlier request already sent
     * by the caller, or already-accepted) and {@code target → currentUserId} (the target already
     * requested the caller, who should accept instead of sending a duplicate, or already-
     * accepted) — since a single {@link Friendship} row can exist for a pair regardless of who
     * initiated it. Only once both checks pass is a new {@code PENDING} row created.
     *
     * @param currentUserId the caller's id (the requester side of the new row)
     * @param request       identifies the target by {@code phoneNumber} or {@code displayName}
     * @return the created request, described from the target's point of view
     * @throws UserNotFoundException if the target cannot be resolved
     * @throws FriendshipException   if the target is the caller, or a relationship already
     *                                 exists between the two (pending in either direction, or
     *                                 already accepted)
     * @throws IllegalArgumentException if neither identifier is provided, or {@code displayName}
     *                                    matches more than one user
     */
    @Transactional
    public FriendResponse sendRequest(Long currentUserId, FriendRequestDto request) {
        User target = resolveTarget(request);

        if (target.getId().equals(currentUserId)) {
            throw new FriendshipException("Không thể tự gửi lời mời kết bạn cho chính mình");
        }

        friendshipRepository.findByUserIdAndFriendId(currentUserId, target.getId())
                .ifPresent(f -> {
                    throw new FriendshipException(f.getStatus() == FriendshipStatus.ACCEPTED
                            ? "Hai người đã là bạn bè" : "Đã gửi lời mời kết bạn trước đó");
                });
        friendshipRepository.findByUserIdAndFriendId(target.getId(), currentUserId)
                .ifPresent(f -> {
                    throw new FriendshipException(f.getStatus() == FriendshipStatus.ACCEPTED
                            ? "Hai người đã là bạn bè"
                            : "Người này đã gửi lời mời kết bạn cho bạn, hãy chấp nhận thay vì gửi lại");
                });

        Friendship friendship = Friendship.builder()
                .userId(currentUserId)
                .friendId(target.getId())
                .status(FriendshipStatus.PENDING)
                .build();
        friendship = friendshipRepository.save(friendship);

        return toResponse(friendship, target);
    }

    /**
     * Accepts a pending incoming request. Called by {@code FriendController.acceptRequest} on
     * {@code PUT /api/v1/friends/requests/{id}/accept}.
     *
     * @param currentUserId the caller's id — must be the {@code friendId} (target) side of the
     *                       pending request, i.e. the one who received it
     * @param friendshipId  the request to accept
     * @return the now-{@code ACCEPTED} friendship, described from the requester's point of view
     * @throws FriendRequestNotFoundException if no pending request with this id is addressed to
     *                                          the caller
     */
    @Transactional
    public FriendResponse acceptRequest(Long currentUserId, Long friendshipId) {
        Friendship friendship = findIncomingPending(currentUserId, friendshipId);
        friendship.setStatus(FriendshipStatus.ACCEPTED);
        friendship = friendshipRepository.save(friendship);

        User requester = userRepository.findById(friendship.getUserId())
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng"));
        return toResponse(friendship, requester);
    }

    /**
     * Rejects a pending incoming request by deleting the row outright (see
     * {@link FriendshipStatus}'s Javadoc for why there is no {@code REJECTED} status) — the
     * sender is free to send a new request afterward. Called by
     * {@code FriendController.rejectRequest} on
     * {@code PUT /api/v1/friends/requests/{id}/reject}.
     *
     * @param currentUserId the caller's id — must be the {@code friendId} (target) side
     * @param friendshipId  the request to reject
     * @throws FriendRequestNotFoundException if no pending request with this id is addressed to
     *                                          the caller
     */
    @Transactional
    public void rejectRequest(Long currentUserId, Long friendshipId) {
        Friendship friendship = findIncomingPending(currentUserId, friendshipId);
        friendshipRepository.delete(friendship);
    }

    /**
     * Removes an existing accepted friendship by deleting the row. Called by
     * {@code FriendController.unfriend} on {@code DELETE /api/v1/friends/{id}}.
     *
     * @param currentUserId the caller's id — must be either side ({@code userId} or
     *                       {@code friendId}) of the accepted friendship
     * @param friendshipId  the friendship to remove
     * @throws FriendRequestNotFoundException if no accepted friendship with this id involves the
     *                                          caller
     */
    @Transactional
    public void unfriend(Long currentUserId, Long friendshipId) {
        Friendship friendship = friendshipRepository.findById(friendshipId)
                .filter(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .filter(f -> f.getUserId().equals(currentUserId) || f.getFriendId().equals(currentUserId))
                .orElseThrow(() -> new FriendRequestNotFoundException("Không tìm thấy quan hệ bạn bè"));
        friendshipRepository.delete(friendship);
    }

    /**
     * Lists the caller's accepted friends. Called by {@code FriendController.listFriends} on
     * {@code GET /api/v1/friends}, and reused by {@link #searchFriends}.
     *
     * @param currentUserId the caller's id (matched against either side of each row — see
     *                       {@link FriendshipRepository#findAcceptedForUser})
     * @return one {@link FriendResponse} per accepted friendship, each describing the other
     *         party
     */
    @Transactional(readOnly = true)
    public List<FriendResponse> listFriends(Long currentUserId) {
        return friendshipRepository.findAcceptedForUser(currentUserId, FriendshipStatus.ACCEPTED).stream()
                .map(f -> toResponse(f, otherUser(f, currentUserId)))
                .toList();
    }

    /**
     * Lists pending requests sent <em>to</em> the caller. Called by
     * {@code FriendController.listPendingRequests} on {@code GET /api/v1/friends/requests}.
     *
     * @param currentUserId the caller's id (matched only against the {@code friendId}/target side)
     * @return one {@link FriendResponse} per pending incoming request, describing the requester
     */
    @Transactional(readOnly = true)
    public List<FriendResponse> listPendingRequests(Long currentUserId) {
        return friendshipRepository.findByFriendIdAndStatus(currentUserId, FriendshipStatus.PENDING).stream()
                .map(f -> toResponse(f, requireUser(f.getUserId())))
                .toList();
    }

    /**
     * Filters the caller's accepted friends by a case-insensitive display-name substring match.
     * Called by {@code FriendController.searchFriends} on
     * {@code GET /api/v1/friends/search?name=} — used when adding trip members in trip-service's
     * UI flow.
     *
     * <p>Implemented as an in-memory filter over {@link #listFriends} rather than a DB query —
     * acceptable at this app's scale (each user has at most a handful of friends, well under
     * 50 total users system-wide), and keeps the "what counts as a friend" logic in one place.
     *
     * @param currentUserId the caller's id
     * @param name          substring to match against display name, case-insensitive;
     *                       {@code null}/blank matches everyone
     * @return the filtered list of {@link FriendResponse}
     */
    @Transactional(readOnly = true)
    public List<FriendResponse> searchFriends(Long currentUserId, String name) {
        String needle = name == null ? "" : name.trim().toLowerCase();
        return listFriends(currentUserId).stream()
                .filter(f -> f.displayName().toLowerCase().contains(needle))
                .toList();
    }

    /**
     * Loads a friendship by id and verifies it is a pending request addressed <em>to</em> the
     * caller — shared by {@link #acceptRequest} and {@link #rejectRequest}, the two actions that
     * only the recipient of a request may perform (the sender cannot accept/reject their own
     * outgoing request).
     *
     * @param currentUserId the caller's id, required to match the row's {@code friendId}
     * @param friendshipId  the row to load
     * @return the matching pending, incoming {@link Friendship}
     * @throws FriendRequestNotFoundException if no such row exists, it isn't addressed to the
     *                                          caller, or it isn't in {@code PENDING} status
     */
    private Friendship findIncomingPending(Long currentUserId, Long friendshipId) {
        return friendshipRepository.findById(friendshipId)
                .filter(f -> f.getFriendId().equals(currentUserId))
                .filter(f -> f.getStatus() == FriendshipStatus.PENDING)
                .orElseThrow(() -> new FriendRequestNotFoundException("Không tìm thấy lời mời kết bạn"));
    }

    /**
     * Resolves the target user of a new friend request. Phone number is checked first (exact
     * match, unique by DB constraint) and takes precedence when both fields are supplied;
     * display name is only accepted when it uniquely identifies one user, since
     * {@code User.displayName} is not unique.
     *
     * @param request the incoming {@link FriendRequestDto}
     * @return the resolved target user
     * @throws UserNotFoundException if neither identifier resolves to a user
     * @throws IllegalArgumentException if neither field is provided, or {@code displayName}
     *                                    matches more than one user
     */
    private User resolveTarget(FriendRequestDto request) {
        if (request.phoneNumber() != null && !request.phoneNumber().isBlank()) {
            return userRepository.findByPhoneNumber(request.phoneNumber())
                    .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng với số điện thoại này"));
        }
        if (request.displayName() != null && !request.displayName().isBlank()) {
            List<User> matches = userRepository.findByDisplayName(request.displayName());
            if (matches.isEmpty()) {
                throw new UserNotFoundException("Không tìm thấy người dùng với tên hiển thị này");
            }
            if (matches.size() > 1) {
                throw new IllegalArgumentException(
                        "Có nhiều người dùng trùng tên hiển thị, vui lòng gửi lời mời bằng số điện thoại");
            }
            return matches.get(0);
        }
        throw new IllegalArgumentException("Cần cung cấp phoneNumber hoặc displayName");
    }

    /**
     * Given a friendship row and "who is asking", resolves whichever side is <em>not</em> the
     * caller — used because a {@link FriendResponse} always describes "the other person",
     * regardless of which side of the directed row the caller happens to be on.
     *
     * @param friendship    the friendship row
     * @param currentUserId the caller's id
     * @return the other party's {@link User} entity
     * @throws UserNotFoundException if that user id no longer resolves to a user
     */
    private User otherUser(Friendship friendship, Long currentUserId) {
        Long otherUserId = friendship.getUserId().equals(currentUserId)
                ? friendship.getFriendId() : friendship.getUserId();
        return requireUser(otherUserId);
    }

    /**
     * @param userId the id to look up
     * @return the matching {@link User} entity
     * @throws UserNotFoundException if no user has this id
     */
    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng"));
    }

    /**
     * @param friendship the friendship row
     * @param otherUser  the party to describe (always the non-caller side — see
     *                   {@link #otherUser})
     * @return the assembled {@link FriendResponse}
     */
    private FriendResponse toResponse(Friendship friendship, User otherUser) {
        return new FriendResponse(
                friendship.getId(), otherUser.getId(), otherUser.getDisplayName(),
                otherUser.getPhoneNumber(), friendship.getStatus());
    }
}
