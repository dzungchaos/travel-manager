package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.exception.TripNotFoundException;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import com.selfutil.travelmanager.trip.repository.TripRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.when;

/** Characterization tests: pin down the "member or 404" rule every trip-scoped service relies on. */
@ExtendWith(MockitoExtension.class)
class TripAccessGuardTest {

    private static final Long TRIP_ID = 1L;
    private static final Long USER_ID = 10L;

    @Mock
    private TripRepository tripRepository;
    @Mock
    private TripMemberRepository tripMemberRepository;

    private TripAccessGuard tripAccessGuard;

    @BeforeEach
    void setUp() {
        tripAccessGuard = new TripAccessGuard(tripRepository, tripMemberRepository);
    }

    @Test
    void requireMembership_member_returnsTheTrip() {
        Trip trip = Trip.builder().id(TRIP_ID).build();
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, USER_ID)).thenReturn(true);

        assertThat(tripAccessGuard.requireMembership(TRIP_ID, USER_ID)).isSameAs(trip);
    }

    @Test
    void requireMembership_missingTripAndNonMember_failTheSameWay() {
        when(tripRepository.findById(2L)).thenReturn(Optional.empty());
        Throwable missingTrip = catchThrowable(() -> tripAccessGuard.requireMembership(2L, USER_ID));

        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(Trip.builder().id(TRIP_ID).build()));
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, USER_ID)).thenReturn(false);
        Throwable notAMember = catchThrowable(() -> tripAccessGuard.requireMembership(TRIP_ID, USER_ID));

        assertThat(missingTrip).isInstanceOf(TripNotFoundException.class).hasMessage("Không tìm thấy chuyến đi");
        assertThat(notAMember).isInstanceOf(TripNotFoundException.class).hasMessage(missingTrip.getMessage());
    }
}
