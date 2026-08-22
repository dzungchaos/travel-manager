package com.selfutil.travelmanager.user.controller;

import com.selfutil.travelmanager.user.dto.request.FriendRequestDto;
import com.selfutil.travelmanager.user.dto.response.FriendResponse;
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

import static com.selfutil.travelmanager.user.controller.UserController.currentUserId;

@RestController
@RequestMapping("/api/v1/friends")
public class FriendController {

    private final FriendService friendService;

    public FriendController(FriendService friendService) {
        this.friendService = friendService;
    }

    @GetMapping
    public ResponseEntity<List<FriendResponse>> listFriends(Authentication authentication) {
        return ResponseEntity.ok(friendService.listFriends(currentUserId(authentication)));
    }

    @GetMapping("/search")
    public ResponseEntity<List<FriendResponse>> searchFriends(Authentication authentication,
                                                                @RequestParam(name = "name", required = false) String name) {
        return ResponseEntity.ok(friendService.searchFriends(currentUserId(authentication), name));
    }

    @GetMapping("/requests")
    public ResponseEntity<List<FriendResponse>> listPendingRequests(Authentication authentication) {
        return ResponseEntity.ok(friendService.listPendingRequests(currentUserId(authentication)));
    }

    @PostMapping("/requests")
    public ResponseEntity<FriendResponse> sendRequest(Authentication authentication,
                                                        @Valid @RequestBody FriendRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(friendService.sendRequest(currentUserId(authentication), request));
    }

    @PutMapping("/requests/{id}/accept")
    public ResponseEntity<FriendResponse> acceptRequest(Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(friendService.acceptRequest(currentUserId(authentication), id));
    }

    @PutMapping("/requests/{id}/reject")
    public ResponseEntity<Void> rejectRequest(Authentication authentication, @PathVariable Long id) {
        friendService.rejectRequest(currentUserId(authentication), id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> unfriend(Authentication authentication, @PathVariable Long id) {
        friendService.unfriend(currentUserId(authentication), id);
        return ResponseEntity.noContent().build();
    }
}
