package com.dongseo.server_hello.signup;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

// the URLs keep the proposal's word "entry"; in code it is a Signup
@RestController
public class SignupController {
    private final SignupService signupService;

    public SignupController(SignupService signupService) {
        this.signupService = signupService;
    }

    // C1 (any logged-in account). Spring fills Authentication from the verified token;
    // getName() is its "sub" claim, so the owner is always the caller.
    // the body is optional: an event without teams needs no association, so no body is fine
    @PostMapping("/api/event/{eventId}/entry")
    public ResponseEntity<SignupResponse> create(@PathVariable Long eventId,
                                                 @Valid @RequestBody(required = false) SignupRequest req,
                                                 Authentication auth) {
        String association = req == null ? null : req.association();
        Signup signup = signupService.create(eventId, auth.getName(), association);
        return ResponseEntity
                .created(URI.create("/api/entry/" + signup.getId()))
                .body(SignupResponse.from(signup));
    }
}
