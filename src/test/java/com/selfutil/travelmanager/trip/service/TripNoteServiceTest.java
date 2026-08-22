package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.request.CreateTripNoteRequest;
import com.selfutil.travelmanager.trip.dto.response.TripNoteResponse;
import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.entity.TripNote;
import com.selfutil.travelmanager.trip.exception.TripNoteNotFoundException;
import com.selfutil.travelmanager.trip.exception.TripNotFoundException;
import com.selfutil.travelmanager.trip.repository.TripNoteRepository;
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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripNoteServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final Long USER_ID = 10L;

    @Mock
    private TripAccessGuard tripAccessGuard;
    @Mock
    private TripNoteRepository tripNoteRepository;

    private TripNoteService tripNoteService;

    @BeforeEach
    void setUp() {
        tripNoteService = new TripNoteService(tripAccessGuard, tripNoteRepository);
        lenient().when(tripAccessGuard.requireMembership(TRIP_ID, USER_ID))
                .thenReturn(Trip.builder().id(TRIP_ID).build());
    }

    @Test
    void createNote_savesAndReturnsResponse() {
        when(tripNoteRepository.save(any(TripNote.class))).thenAnswer(inv -> {
            TripNote note = inv.getArgument(0);
            note.setId(5L);
            return note;
        });

        TripNoteResponse response = tripNoteService.createNote(TRIP_ID, USER_ID, new CreateTripNoteRequest("Link ảnh: https://photos.google.com/abc"));

        assertThat(response.id()).isEqualTo(5L);
        assertThat(response.tripId()).isEqualTo(TRIP_ID);
        assertThat(response.content()).isEqualTo("Link ảnh: https://photos.google.com/abc");
        assertThat(response.createdBy()).isEqualTo(USER_ID);
    }

    @Test
    void createNote_notTripMember_throwsAndNeverSaves() {
        when(tripAccessGuard.requireMembership(TRIP_ID, 99L)).thenThrow(new TripNotFoundException("Không tìm thấy chuyến đi"));

        assertThatThrownBy(() -> tripNoteService.createNote(TRIP_ID, 99L, new CreateTripNoteRequest("note")))
                .isInstanceOf(TripNotFoundException.class);
        verify(tripNoteRepository, never()).save(any());
    }

    @Test
    void listNotes_returnsRepositoryOrderedList() {
        TripNote note1 = TripNote.builder().id(1L).tripId(TRIP_ID).content("Chuyến này vui").createdBy(USER_ID).build();
        TripNote note2 = TripNote.builder().id(2L).tripId(TRIP_ID).content("https://photos.google.com/xyz").createdBy(USER_ID).build();
        when(tripNoteRepository.findByTripIdOrderByCreatedAtDesc(TRIP_ID)).thenReturn(List.of(note2, note1));

        List<TripNoteResponse> result = tripNoteService.listNotes(TRIP_ID, USER_ID);

        assertThat(result).extracting(TripNoteResponse::id).containsExactly(2L, 1L);
    }

    @Test
    void deleteNote_existingNoteInTrip_deletesIt() {
        TripNote note = TripNote.builder().id(3L).tripId(TRIP_ID).content("x").createdBy(USER_ID).build();
        when(tripNoteRepository.findById(3L)).thenReturn(Optional.of(note));

        tripNoteService.deleteNote(TRIP_ID, USER_ID, 3L);

        verify(tripNoteRepository).delete(note);
    }

    @Test
    void deleteNote_belongsToDifferentTrip_throwsNotFound() {
        TripNote note = TripNote.builder().id(3L).tripId(999L).content("x").createdBy(USER_ID).build();
        when(tripNoteRepository.findById(3L)).thenReturn(Optional.of(note));

        assertThatThrownBy(() -> tripNoteService.deleteNote(TRIP_ID, USER_ID, 3L))
                .isInstanceOf(TripNoteNotFoundException.class);
    }

    @Test
    void deleteNote_doesNotExist_throwsNotFound() {
        when(tripNoteRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tripNoteService.deleteNote(TRIP_ID, USER_ID, 404L))
                .isInstanceOf(TripNoteNotFoundException.class);
    }
}
