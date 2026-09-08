package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.request.CreateTripNoteRequest;
import com.selfutil.travelmanager.trip.dto.response.TripNoteResponse;
import com.selfutil.travelmanager.trip.entity.TripNote;
import com.selfutil.travelmanager.trip.exception.TripNoteNotFoundException;
import com.selfutil.travelmanager.trip.repository.TripNoteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Layer: service. Free-form notes on a trip (e.g. a Google Photos folder link, "chuyến này
 * vui"). Any trip member can add/view/delete — same low-friction permission model as
 * Places/Expenses (docs/CLAUDE.md: family/friends app, <50 users, no per-item ownership).
 */
@Service
public class TripNoteService {

    private final TripAccessGuard tripAccessGuard;
    private final TripNoteRepository tripNoteRepository;

    public TripNoteService(TripAccessGuard tripAccessGuard, TripNoteRepository tripNoteRepository) {
        this.tripAccessGuard = tripAccessGuard;
        this.tripNoteRepository = tripNoteRepository;
    }

    /**
     * Called by {@code POST /api/v1/trips/{tripId}/notes} (TripNoteForm in web-app's
     * TripDetailPage "Ghi chú" tab / TripNotesScreen in mobile-app).
     *
     * @param tripId  the trip to attach the note to
     * @param userId  the caller's user id, from their JWT — must be a trip member; recorded
     *                as {@code createdBy} but grants no special rights over the note
     * @param request the note text (max 2000 chars)
     * @return the created note
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     */
    @Transactional
    public TripNoteResponse createNote(Long tripId, Long userId, CreateTripNoteRequest request) {
        tripAccessGuard.requireMembership(tripId, userId);
        TripNote note = tripNoteRepository.save(TripNote.builder()
                .tripId(tripId)
                .content(request.content())
                .createdBy(userId)
                .build());
        return toResponse(note);
    }

    /**
     * Called by {@code GET /api/v1/trips/{tripId}/notes} (loaded with the "Ghi chú" tab in
     * web-app's TripDetailPage / TripNotesScreen in mobile-app).
     *
     * @param tripId the trip whose notes to list
     * @param userId the caller's user id, from their JWT — must be a trip member
     * @return every note of the trip, newest first
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     */
    @Transactional(readOnly = true)
    public List<TripNoteResponse> listNotes(Long tripId, Long userId) {
        tripAccessGuard.requireMembership(tripId, userId);
        return tripNoteRepository.findByTripIdOrderByCreatedAtDesc(tripId).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Called by {@code DELETE /api/v1/trips/{tripId}/notes/{noteId}} (the delete action on
     * TripNoteList in web-app / TripNotesScreen in mobile-app). Any trip member can delete
     * any note — there is no "only the author can delete" restriction, by design (see class
     * Javadoc).
     *
     * @param tripId the trip the note must belong to
     * @param userId the caller's user id, from their JWT — must be a trip member (need not
     *               be the note's creator)
     * @param noteId the note to delete
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     * @throws TripNoteNotFoundException if the note doesn't exist or belongs to a different trip
     */
    @Transactional
    public void deleteNote(Long tripId, Long userId, Long noteId) {
        tripAccessGuard.requireMembership(tripId, userId);
        TripNote note = tripNoteRepository.findById(noteId)
                .filter(n -> n.getTripId().equals(tripId))
                .orElseThrow(() -> new TripNoteNotFoundException("Không tìm thấy ghi chú"));
        tripNoteRepository.delete(note);
    }

    /** Maps a {@link TripNote} entity to the API's {@link TripNoteResponse}. */
    private TripNoteResponse toResponse(TripNote note) {
        return new TripNoteResponse(note.getId(), note.getTripId(), note.getContent(), note.getCreatedBy(), note.getCreatedAt());
    }
}
