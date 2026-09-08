package com.selfutil.travelmanager.user.repository;

import com.selfutil.travelmanager.user.entity.Friendship;
import com.selfutil.travelmanager.user.entity.FriendshipStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository (layer: repository) for {@link Friendship}. Note that
 * {@code Friendship} rows are directed ({@link Friendship#getUserId()} = requester,
 * {@link Friendship#getFriendId()} = target) even after acceptance, which is why several finders
 * below only look in one direction while {@link #findAcceptedForUser} deliberately checks both.
 */
public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

    /**
     * Looks up the friendship row for one specific ordered pair — used by
     * {@code FriendService.sendRequest} to check for an existing relationship <em>in the
     * direction being checked</em> before creating a new request (called twice: once each
     * direction, to catch both "already requested" and "they already requested you").
     *
     * @param userId   the requester side to match
     * @param friendId the target side to match
     * @return the matching row, or empty if this exact directed pair has no relationship yet
     */
    Optional<Friendship> findByUserIdAndFriendId(Long userId, Long friendId);

    /**
     * Incoming requests addressed to {@code friendId} in a given status — used by
     * {@code FriendService.listPendingRequests} (status {@code PENDING}) to show "requests sent
     * to me". A custom derived query rather than reusing {@link #findByUserId} because the
     * direction is reversed (target side, not requester side) and a status filter is needed.
     *
     * @param friendId the target user's id
     * @param status   the status to filter by (in practice always {@code PENDING} today)
     * @return matching rows, most-recent-first is not guaranteed (no explicit ordering)
     */
    List<Friendship> findByFriendIdAndStatus(Long friendId, FriendshipStatus status);

    /**
     * All accepted friendships involving {@code userId} on <em>either</em> side — this needs a
     * custom {@code @Query} (rather than a derived method) because a friendship is a directed
     * row but "my friends" must include rows where the user is either the original requester or
     * the original target; a derived {@code findByUserIdOrFriendIdAndStatus} would AND the
     * status onto only the second condition, not both, so an explicit JPQL {@code OR} grouped
     * with the status check is required for correctness. Backs
     * {@code FriendService.listFriends}/{@code searchFriends}.
     *
     * @param userId the user whose friendships to find (matched against either column)
     * @param status the status to filter by (in practice always {@code ACCEPTED} today)
     * @return every accepted friendship row where {@code userId} is either side
     */
    @Query("SELECT f FROM Friendship f WHERE (f.userId = :userId OR f.friendId = :userId) AND f.status = :status")
    List<Friendship> findAcceptedForUser(@Param("userId") Long userId, @Param("status") FriendshipStatus status);
}
