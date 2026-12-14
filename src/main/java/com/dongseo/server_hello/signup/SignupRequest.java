package com.dongseo.server_hello.signup;

import jakarta.validation.constraints.Size;

// C1 and C5 body: only the team to play for. The event comes from the URL and the owner from the token,
// so a client can never sign someone else up or pick another event through the body
public record SignupRequest(
        @Size(max = 50, message = "association must be at most 50 characters")
        String association
) {
    // "" or "  " means no team (stored as NULL), the same as leaving it out
    public SignupRequest {
        association = association == null || association.isBlank() ? null : association.strip();
    }
}
