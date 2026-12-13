package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.request.AddTripMemberRequest;
import com.selfutil.travelmanager.trip.dto.response.TripMemberResponse;
import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.entity.TripMember;
import com.selfutil.travelmanager.trip.exception.NotFriendException;
import com.selfutil.travelmanager.trip.exception.TripNotFoundException;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import com.selfutil.travelmanager.trip.service.external.UserSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Characterization tests: pin down who may add whom to a trip. */
@ExtendWith(MockitoExtension.class)
class TripMemberServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final Long CALLER_ID = 10L;
    private static final Long FRIEND_ID = 20L;
    private static final String TOKEN = "Bearer token";
    private static final AddTripMemberRequest REQUEST = new AddTripMemberRequest(FRIEND_ID);

    @Mock
    private TripAccessGuard tripAccessGuard;
    @Mock
    private TripMemberRepository tripMemberRepository;
    @Mock
    private UserServiceClient userServiceClient;

    private TripMemberService tripMemberService;

    @BeforeEach
    void setUp() {
        tripMemberService = new TripMemberService(tripAccessGuard, tripMemberRepository, userServiceClient);
    }

    @Test
    void addMember_friendNotYetMember_savesThemAndReturnsTheirProfile() {
        when(tripAccessGuard.requireMembership(TRIP_ID, CALLER_ID)).thenReturn(Trip.builder().id(TRIP_ID).build());
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, FRIEND_ID)).thenReturn(false);
        when(userServiceClient.isFriend(TOKEN, FRIEND_ID)).thenReturn(true);
        when(tripMemberRepository.save(any(TripMember.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userServiceClient.getUser(TOKEN, FRIEND_ID))
                .thenReturn(new UserSummary(FRIEND_ID, "Lan", "https://example.test/lan.png"));

        TripMemberResponse response = tripMemberService.addMember(TRIP_ID, CALLER_ID, TOKEN, REQUEST);

        ArgumentCaptor<TripMember> saved = ArgumentCaptor.forClass(TripMember.class);
        verify(tripMemberRepository).save(saved.capture());
        assertThat(saved.getValue().getTripId()).isEqualTo(TRIP_ID);
        assertThat(saved.getValue().getUserId()).isEqualTo(FRIEND_ID);
        assertThat(response.userId()).isEqualTo(FRIEND_ID);
        assertThat(response.displayName()).isEqualTo("Lan");
        assertThat(response.avatarUrl()).isEqualTo("https://example.test/lan.png");
    }

    @Test
    void addMember_callerNotTripMember_throwsTripNotFoundAndChangesNothing() {
        when(tripAccessGuard.requireMembership(TRIP_ID, CALLER_ID))
                .thenThrow(new TripNotFoundException("Không tìm thấy chuyến đi"));

        assertThatThrownBy(() -> tripMemberService.addMember(TRIP_ID, CALLER_ID, TOKEN, REQUEST))
                .isInstanceOf(TripNotFoundException.class);
        verifyNoInteractions(tripMemberRepository, userServiceClient);
    }

    @Test
    void addMember_alreadyMember_throwsBeforeCheckingFriendship() {
        when(tripAccessGuard.requireMembership(TRIP_ID, CALLER_ID)).thenReturn(Trip.builder().id(TRIP_ID).build());
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, FRIEND_ID)).thenReturn(true);

        assertThatThrownBy(() -> tripMemberService.addMember(TRIP_ID, CALLER_ID, TOKEN, REQUEST))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(userServiceClient);
        verify(tripMemberRepository, never()).save(any());
    }

    @Test
    void addMember_notAFriend_throwsNotFriendAndSavesNothing() {
        when(tripAccessGuard.requireMembership(TRIP_ID, CALLER_ID)).thenReturn(Trip.builder().id(TRIP_ID).build());
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, FRIEND_ID)).thenReturn(false);
        when(userServiceClient.isFriend(TOKEN, FRIEND_ID)).thenReturn(false);

        assertThatThrownBy(() -> tripMemberService.addMember(TRIP_ID, CALLER_ID, TOKEN, REQUEST))
                .isInstanceOf(NotFriendException.class);
        verify(tripMemberRepository, never()).save(any());
    }
}
