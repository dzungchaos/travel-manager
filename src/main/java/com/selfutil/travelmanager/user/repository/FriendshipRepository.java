package com.selfutil.travelmanager.user.repository;

import com.selfutil.travelmanager.user.entity.Friendship;
import com.selfutil.travelmanager.user.entity.FriendshipStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

    List<Friendship> findByUserId(Long userId);

    Optional<Friendship> findByUserIdAndFriendId(Long userId, Long friendId);

    List<Friendship> findByFriendIdAndStatus(Long friendId, FriendshipStatus status);

    @Query("SELECT f FROM Friendship f WHERE (f.userId = :userId OR f.friendId = :userId) AND f.status = :status")
    List<Friendship> findAcceptedForUser(@Param("userId") Long userId, @Param("status") FriendshipStatus status);
}
