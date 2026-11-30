package com.selfutil.travelmanager.trip.controller;

import com.selfutil.travelmanager.trip.dto.request.CreateTripNoteRequest;
import com.selfutil.travelmanager.trip.dto.response.TripNoteResponse;
import com.selfutil.travelmanager.trip.service.TripNoteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.selfutil.travelmanager.trip.util.AuthUtils.currentUserId;

/**
 * Layer: controller ({@code /api/v1/trips/{tripId}/notes}). Trip note CRUD (create/list/delete;
 * no update endpoint) — all delegate to {@link TripNoteService}. Requires a valid JWT.
 */
@RestController
@RequestMapping("/api/v1/trips/{tripId}/notes")
public class TripNoteController {

    private final TripNoteService tripNoteService;

    public TripNoteController(TripNoteService tripNoteService) {
        this.tripNoteService = tripNoteService;
    }

    /**
     * {@code POST /api/v1/trips/{tripId}/notes} — adds a free-form note to the trip. Called
     * from TripNoteForm in web-app's TripDetailPage "Ghi chú" tab / mobile-app's
     * TripNotesScreen, when the user submits the note form.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip to attach the note to
     * @param request        {@code {content}} (max 2000 chars)
     * @return {@code 201} with the created {@link TripNoteResponse};
     *         {@code 404} if the trip doesn't exist or the caller isn't a member
     */
    @PostMapping
    public ResponseEntity<TripNoteResponse> createNote(Authentication authentication,
                                                          @PathVariable Long tripId,
                                                          @Valid @RequestBody CreateTripNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tripNoteService.createNote(tripId, currentUserId(authentication), request));
    }

    /**
     * {@code GET /api/v1/trips/{tripId}/notes} — lists a trip's notes, newest first. Called
     * whenever web-app's TripDetailPage "Ghi chú" tab / mobile-app's TripNotesScreen loads.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip whose notes to list
     * @return {@code 200} with the {@link TripNoteResponse} list, newest first;
     *         {@code 404} if the trip doesn't exist or the caller isn't a member
     */
    @GetMapping
    public ResponseEntity<List<TripNoteResponse>> listNotes(Authentication authentication, @PathVariable Long tripId) {
        return ResponseEntity.ok(tripNoteService.listNotes(tripId, currentUserId(authentication)));
    }

    /**
     * {@code DELETE /api/v1/trips/{tripId}/notes/{noteId}} — deletes a note; any trip member
     * may delete any note, not only its author (see {@code TripNoteService} class Javadoc).
     * Called from the delete action on TripNoteList in web-app / mobile-app's TripNotesScreen.
     *
     * @param authentication the caller's authenticated identity (JWT-derived) — must be a trip member
     * @param tripId         the trip the note must belong to
     * @param noteId         the note to delete
     * @return {@code 204} with no body;
     *         {@code 404} if the trip doesn't exist, the caller isn't a member, or the note
     *         doesn't exist / belongs to a different trip
     */
    @DeleteMapping("/{noteId}")
    public ResponseEntity<Void> deleteNote(Authentication authentication, @PathVariable Long tripId, @PathVariable Long noteId) {
        tripNoteService.deleteNote(tripId, currentUserId(authentication), noteId);
        return ResponseEntity.noContent().build();
    }
}
