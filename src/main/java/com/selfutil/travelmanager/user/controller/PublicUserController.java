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
 * Public-profile lookup for other authenticated users/services (e.g. trip-service
 * showing member display names). No phone number or other sensitive data exposed.
 */
@RestController
@RequestMapping("/api/v1/users")
public class PublicUserController {

    private final UserService userService;

    public PublicUserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<PublicUserResponse> getPublicProfile(@PathVariable Long id) {
        return ResponseEntity.ok(userService.getPublicProfile(id));
    }

    /** Look up a user by exact phone number — used by the "search by phone to add a friend" flow. */
    @GetMapping("/search")
    public ResponseEntity<PublicUserResponse> searchByPhone(@RequestParam String phone) {
        return ResponseEntity.ok(userService.getPublicProfileByPhone(phone));
    }
}
