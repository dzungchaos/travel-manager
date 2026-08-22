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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FriendServiceTest {

    private static final Long ALICE_ID = 1L;
    private static final Long BOB_ID = 2L;

    @Mock
    private FriendshipRepository friendshipRepository;
    @Mock
    private UserRepository userRepository;

    private FriendService friendService;
    private User bob;

    @BeforeEach
    void setUp() {
        friendService = new FriendService(friendshipRepository, userRepository);
        bob = User.builder().id(BOB_ID).phoneNumber("0900000002").displayName("Bob").build();
    }

    @Test
    void sendRequest_byPhoneNumber_createsPendingFriendship() {
        when(userRepository.findByPhoneNumber("0900000002")).thenReturn(Optional.of(bob));
        when(friendshipRepository.findByUserIdAndFriendId(ALICE_ID, BOB_ID)).thenReturn(Optional.empty());
        when(friendshipRepository.findByUserIdAndFriendId(BOB_ID, ALICE_ID)).thenReturn(Optional.empty());
        when(friendshipRepository.save(any(Friendship.class))).thenAnswer(invocation -> {
            Friendship f = invocation.getArgument(0);
            f.setId(10L);
            return f;
        });

        FriendResponse response = friendService.sendRequest(ALICE_ID, new FriendRequestDto("0900000002", null));

        assertThat(response.friendshipId()).isEqualTo(10L);
        assertThat(response.status()).isEqualTo(FriendshipStatus.PENDING);
        assertThat(response.userId()).isEqualTo(BOB_ID);
    }

    @Test
    void sendRequest_toSelf_throwsFriendshipException() {
        User alice = User.builder().id(ALICE_ID).phoneNumber("0900000001").build();
        when(userRepository.findByPhoneNumber("0900000001")).thenReturn(Optional.of(alice));

        assertThatThrownBy(() -> friendService.sendRequest(ALICE_ID, new FriendRequestDto("0900000001", null)))
                .isInstanceOf(FriendshipException.class);
    }

    @Test
    void sendRequest_alreadyAccepted_throwsFriendshipException() {
        when(userRepository.findByPhoneNumber("0900000002")).thenReturn(Optional.of(bob));
        Friendship existing = Friendship.builder().id(5L).userId(ALICE_ID).friendId(BOB_ID)
                .status(FriendshipStatus.ACCEPTED).build();
        when(friendshipRepository.findByUserIdAndFriendId(ALICE_ID, BOB_ID)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> friendService.sendRequest(ALICE_ID, new FriendRequestDto("0900000002", null)))
                .isInstanceOf(FriendshipException.class)
                .hasMessageContaining("đã là bạn bè");
    }

    @Test
    void sendRequest_reversePendingExists_throwsFriendshipException() {
        when(userRepository.findByPhoneNumber("0900000002")).thenReturn(Optional.of(bob));
        when(friendshipRepository.findByUserIdAndFriendId(ALICE_ID, BOB_ID)).thenReturn(Optional.empty());
        Friendship reverse = Friendship.builder().id(6L).userId(BOB_ID).friendId(ALICE_ID)
                .status(FriendshipStatus.PENDING).build();
        when(friendshipRepository.findByUserIdAndFriendId(BOB_ID, ALICE_ID)).thenReturn(Optional.of(reverse));

        assertThatThrownBy(() -> friendService.sendRequest(ALICE_ID, new FriendRequestDto("0900000002", null)))
                .isInstanceOf(FriendshipException.class)
                .hasMessageContaining("chấp nhận");
    }

    @Test
    void sendRequest_ambiguousDisplayName_throwsIllegalArgument() {
        User bob2 = User.builder().id(3L).displayName("Bob").build();
        when(userRepository.findByDisplayName("Bob")).thenReturn(List.of(bob, bob2));

        assertThatThrownBy(() -> friendService.sendRequest(ALICE_ID, new FriendRequestDto(null, "Bob")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sendRequest_withoutIdentifiers_throwsIllegalArgument() {
        assertThatThrownBy(() -> friendService.sendRequest(ALICE_ID, new FriendRequestDto(null, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sendRequest_unknownPhoneNumber_throwsUserNotFound() {
        when(userRepository.findByPhoneNumber("0900000002")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> friendService.sendRequest(ALICE_ID, new FriendRequestDto("0900000002", null)))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void acceptRequest_asRecipient_setsAccepted() {
        Friendship friendship = Friendship.builder().id(10L).userId(ALICE_ID).friendId(BOB_ID)
                .status(FriendshipStatus.PENDING).build();
        when(friendshipRepository.findById(10L)).thenReturn(Optional.of(friendship));
        when(friendshipRepository.save(any(Friendship.class))).thenAnswer(inv -> inv.getArgument(0));
        User alice = User.builder().id(ALICE_ID).displayName("Alice").phoneNumber("0900000001").build();
        when(userRepository.findById(ALICE_ID)).thenReturn(Optional.of(alice));

        FriendResponse response = friendService.acceptRequest(BOB_ID, 10L);

        assertThat(response.status()).isEqualTo(FriendshipStatus.ACCEPTED);
        assertThat(friendship.getStatus()).isEqualTo(FriendshipStatus.ACCEPTED);
    }

    @Test
    void acceptRequest_byNonRecipient_throwsNotFound() {
        Friendship friendship = Friendship.builder().id(10L).userId(ALICE_ID).friendId(BOB_ID)
                .status(FriendshipStatus.PENDING).build();
        when(friendshipRepository.findById(10L)).thenReturn(Optional.of(friendship));

        // Alice (the sender) cannot accept her own outgoing request.
        assertThatThrownBy(() -> friendService.acceptRequest(ALICE_ID, 10L))
                .isInstanceOf(FriendRequestNotFoundException.class);
    }

    @Test
    void rejectRequest_asRecipient_deletesFriendship() {
        Friendship friendship = Friendship.builder().id(10L).userId(ALICE_ID).friendId(BOB_ID)
                .status(FriendshipStatus.PENDING).build();
        when(friendshipRepository.findById(10L)).thenReturn(Optional.of(friendship));

        friendService.rejectRequest(BOB_ID, 10L);

        org.mockito.Mockito.verify(friendshipRepository).delete(friendship);
    }

    @Test
    void unfriend_acceptedFriendship_deletesIt() {
        Friendship friendship = Friendship.builder().id(10L).userId(ALICE_ID).friendId(BOB_ID)
                .status(FriendshipStatus.ACCEPTED).build();
        when(friendshipRepository.findById(10L)).thenReturn(Optional.of(friendship));

        friendService.unfriend(ALICE_ID, 10L);

        org.mockito.Mockito.verify(friendshipRepository).delete(friendship);
    }

    @Test
    void unfriend_notAParticipant_throwsNotFound() {
        Friendship friendship = Friendship.builder().id(10L).userId(ALICE_ID).friendId(BOB_ID)
                .status(FriendshipStatus.ACCEPTED).build();
        when(friendshipRepository.findById(10L)).thenReturn(Optional.of(friendship));

        assertThatThrownBy(() -> friendService.unfriend(99L, 10L))
                .isInstanceOf(FriendRequestNotFoundException.class);
    }

    @Test
    void searchFriends_filtersCaseInsensitively() {
        Friendship friendship = Friendship.builder().id(10L).userId(ALICE_ID).friendId(BOB_ID)
                .status(FriendshipStatus.ACCEPTED).build();
        when(friendshipRepository.findAcceptedForUser(ALICE_ID, FriendshipStatus.ACCEPTED))
                .thenReturn(List.of(friendship));
        when(userRepository.findById(BOB_ID)).thenReturn(Optional.of(bob));

        List<FriendResponse> results = friendService.searchFriends(ALICE_ID, "BO");

        assertThat(results).hasSize(1);
        assertThat(results.get(0).displayName()).isEqualTo("Bob");
    }
}
