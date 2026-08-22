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
 * Free-form notes on a trip (e.g. a Google Photos folder link, "chuyến này vui").
 * Any trip member can add/view/delete — same low-friction permission model as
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

    @Transactional(readOnly = true)
    public List<TripNoteResponse> listNotes(Long tripId, Long userId) {
        tripAccessGuard.requireMembership(tripId, userId);
        return tripNoteRepository.findByTripIdOrderByCreatedAtDesc(tripId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void deleteNote(Long tripId, Long userId, Long noteId) {
        tripAccessGuard.requireMembership(tripId, userId);
        TripNote note = tripNoteRepository.findById(noteId)
                .filter(n -> n.getTripId().equals(tripId))
                .orElseThrow(() -> new TripNoteNotFoundException("Không tìm thấy ghi chú"));
        tripNoteRepository.delete(note);
    }

    private TripNoteResponse toResponse(TripNote note) {
        return new TripNoteResponse(note.getId(), note.getTripId(), note.getContent(), note.getCreatedBy(), note.getCreatedAt());
    }
}
