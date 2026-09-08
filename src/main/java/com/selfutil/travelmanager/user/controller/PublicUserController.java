package com.selfutil.travelmanager.user.controller;

import com.selfutil.travelmanager.user.dto.response.PublicUserResponse;
import com.selfutil.travelmanager.user.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller (layer: controller) for looking up <em>other</em> users' public profiles —
 * used both by other authenticated users (to find someone to friend) and, indirectly, by
 * {@code trip-service} (which forwards the caller's own JWT when it needs a member's display
 * name for an expense/settlement view). Requires JWT like the rest of {@code /api/v1/users/**}
 * (see {@code SecurityConfig}), but unlike {@link UserController} does not require the target to
 * be a friend of the caller. Never exposes phone number or any other sensitive field — see
 * {@link PublicUserResponse}.
 */
@RestController
@RequestMapping("/api/v1/users")
public class PublicUserController {

    private final UserService userService;

    public PublicUserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * {@code GET /api/v1/users/{id}} — public profile of any user by id.
     *
     * <p>Called when: web-app/mobile-app render a member's name/avatar on trip screens (member
     * list, expense "paid by", settlement transactions) after trip-service returns raw user ids.
     *
     * @param id the target user's id
     * @return {@code 200} with {@link PublicUserResponse} ({@code id}, {@code displayName},
     *         {@code avatarUrl})
     * @throws com.selfutil.travelmanager.user.exception.UserNotFoundException mapped to
     *         {@code 404} when no user has this id
     */
    @GetMapping("/{id}")
    public ResponseEntity<PublicUserResponse> getPublicProfile(@PathVariable Long id) {
        return ResponseEntity.ok(userService.getPublicProfile(id));
    }

    /**
     * {@code GET /api/v1/users/search?phone=} — look up a user by <em>exact</em> phone number.
     *
     * <p>Called when: user types a phone number into the "add friend" search box on the friends
     * screen, to confirm the target's display name before calling
     * {@code POST /api/v1/friends/requests} (find first, then confirm, then send — as opposed to
     * {@code GET /api/v1/friends/search?name=} in {@link FriendController}, which searches
     * within friends already added).
     *
     * @param phone exact phone number to match (no partial/fuzzy search, to avoid casually
     *               enumerating registered numbers)
     * @return {@code 200} with {@link PublicUserResponse}
     * @throws com.selfutil.travelmanager.user.exception.UserNotFoundException mapped to
     *         {@code 404} when no user has this phone number
     */
    @GetMapping("/search")
    public ResponseEntity<PublicUserResponse> searchByPhone(@RequestParam String phone) {
        return ResponseEntity.ok(userService.getPublicProfileByPhone(phone));
    }
}
