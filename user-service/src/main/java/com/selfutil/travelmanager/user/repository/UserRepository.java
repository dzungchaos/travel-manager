package com.selfutil.travelmanager.user.repository;

import com.selfutil.travelmanager.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository (layer: repository) for {@link User}. All three custom finders are
 * plain derived queries (Spring Data generates the implementation from the method name — no
 * {@code @Query} needed).
 */
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Looks up a user by their unique login identifier — used by {@code AuthService.login} to
     * authenticate, {@code UserService.getPublicProfileByPhone} for the "search by phone" friend
     * flow, and {@code PasswordResetService} to resolve/validate a forgot-password request.
     *
     * @param phoneNumber exact phone number to match
     * @return the matching user, or empty if no account has this phone number
     */
    Optional<User> findByPhoneNumber(String phoneNumber);

    /**
     * Existence check without loading a full entity — used by
     * {@code AuthService.register} (reject duplicate registration) and
     * {@code PasswordResetService.createResetRequest} (reject a forgot-password request for an
     * unregistered number) where only a boolean is needed, not the row itself.
     *
     * @param phoneNumber exact phone number to check
     * @return {@code true} if a user with this phone number already exists
     */
    boolean existsByPhoneNumber(String phoneNumber);

    /**
     * Looks up users by exact display name — used by {@code FriendService.resolveTarget} for the
     * "send a friend request by display name" path. Returns a list (not {@code Optional<User>})
     * because display names are not unique; the caller treats zero matches as
     * {@code UserNotFoundException} and more than one as an ambiguous-input error asking the
     * caller to use phone number instead.
     *
     * @param displayName exact display name to match
     * @return all users with this exact display name (commonly 0 or 1, but not guaranteed to be)
     */
    List<User> findByDisplayName(String displayName);
}
