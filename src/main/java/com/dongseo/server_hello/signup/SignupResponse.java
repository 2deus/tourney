package com.dongseo.server_hello.signup;

import java.time.LocalDateTime;

// what C1-C5 send back. Only the owner's username, never the account itself (no password hash, no role)
public record SignupResponse(
        Long id,
        Long eventId,
        String eventName,
        String owner,
        String association,     // null in an event without teams
        LocalDateTime createdAt
) {
    // reads the event and the owner, so the caller must have loaded both (the repository's JOIN FETCH queries do)
    public static SignupResponse from(Signup s) {
        return new SignupResponse(s.getId(), s.getPlayingIn().getId(), s.getPlayingIn().getName(),
                s.getOwner().getUsername(), s.getAssociation(), s.getCreatedAt());
    }
}
