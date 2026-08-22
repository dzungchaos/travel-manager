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

@RestController
@RequestMapping("/api/v1/trips/{tripId}/notes")
public class TripNoteController {

    private final TripNoteService tripNoteService;

    public TripNoteController(TripNoteService tripNoteService) {
        this.tripNoteService = tripNoteService;
    }

    @PostMapping
    public ResponseEntity<TripNoteResponse> createNote(Authentication authentication,
                                                          @PathVariable Long tripId,
                                                          @Valid @RequestBody CreateTripNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tripNoteService.createNote(tripId, currentUserId(authentication), request));
    }

    @GetMapping
    public ResponseEntity<List<TripNoteResponse>> listNotes(Authentication authentication, @PathVariable Long tripId) {
        return ResponseEntity.ok(tripNoteService.listNotes(tripId, currentUserId(authentication)));
    }

    @DeleteMapping("/{noteId}")
    public ResponseEntity<Void> deleteNote(Authentication authentication, @PathVariable Long tripId, @PathVariable Long noteId) {
        tripNoteService.deleteNote(tripId, currentUserId(authentication), noteId);
        return ResponseEntity.noContent().build();
    }
}
