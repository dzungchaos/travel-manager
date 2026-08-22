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

@Service
public class FriendService {

    private final FriendshipRepository friendshipRepository;
    private final UserRepository userRepository;

    public FriendService(FriendshipRepository friendshipRepository, UserRepository userRepository) {
        this.friendshipRepository = friendshipRepository;
        this.userRepository = userRepository;
    }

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

    @Transactional
    public FriendResponse acceptRequest(Long currentUserId, Long friendshipId) {
        Friendship friendship = findIncomingPending(currentUserId, friendshipId);
        friendship.setStatus(FriendshipStatus.ACCEPTED);
        friendship = friendshipRepository.save(friendship);

        User requester = userRepository.findById(friendship.getUserId())
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng"));
        return toResponse(friendship, requester);
    }

    @Transactional
    public void rejectRequest(Long currentUserId, Long friendshipId) {
        Friendship friendship = findIncomingPending(currentUserId, friendshipId);
        friendshipRepository.delete(friendship);
    }

    @Transactional
    public void unfriend(Long currentUserId, Long friendshipId) {
        Friendship friendship = friendshipRepository.findById(friendshipId)
                .filter(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .filter(f -> f.getUserId().equals(currentUserId) || f.getFriendId().equals(currentUserId))
                .orElseThrow(() -> new FriendRequestNotFoundException("Không tìm thấy quan hệ bạn bè"));
        friendshipRepository.delete(friendship);
    }

    @Transactional(readOnly = true)
    public List<FriendResponse> listFriends(Long currentUserId) {
        return friendshipRepository.findAcceptedForUser(currentUserId, FriendshipStatus.ACCEPTED).stream()
                .map(f -> toResponse(f, otherUser(f, currentUserId)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FriendResponse> listPendingRequests(Long currentUserId) {
        return friendshipRepository.findByFriendIdAndStatus(currentUserId, FriendshipStatus.PENDING).stream()
                .map(f -> toResponse(f, requireUser(f.getUserId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FriendResponse> searchFriends(Long currentUserId, String name) {
        String needle = name == null ? "" : name.trim().toLowerCase();
        return listFriends(currentUserId).stream()
                .filter(f -> f.displayName().toLowerCase().contains(needle))
                .toList();
    }

    private Friendship findIncomingPending(Long currentUserId, Long friendshipId) {
        return friendshipRepository.findById(friendshipId)
                .filter(f -> f.getFriendId().equals(currentUserId))
                .filter(f -> f.getStatus() == FriendshipStatus.PENDING)
                .orElseThrow(() -> new FriendRequestNotFoundException("Không tìm thấy lời mời kết bạn"));
    }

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

    private User otherUser(Friendship friendship, Long currentUserId) {
        Long otherUserId = friendship.getUserId().equals(currentUserId)
                ? friendship.getFriendId() : friendship.getUserId();
        return requireUser(otherUserId);
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng"));
    }

    private FriendResponse toResponse(Friendship friendship, User otherUser) {
        return new FriendResponse(
                friendship.getId(), otherUser.getId(), otherUser.getDisplayName(),
                otherUser.getPhoneNumber(), friendship.getStatus());
    }
}
