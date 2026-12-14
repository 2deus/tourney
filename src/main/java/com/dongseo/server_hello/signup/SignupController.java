package com.dongseo.server_hello.signup;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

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

    // C2 (anyone): an event's entries, in the order they were made
    @SecurityRequirements()     // public: no padlock in Swagger
    @GetMapping("/api/event/{eventId}/entry")
    public List<SignupResponse> listForEvent(@PathVariable Long eventId) {
        return signupService.listForEvent(eventId).stream()
                .map(SignupResponse::from)
                .toList();
    }

    // C3 (logged in): the caller's own entries. Mapped before /{id}, though Spring would pick the
    // literal "mine" over the {id} pattern anyway
    @GetMapping("/api/entry/mine")
    public List<SignupResponse> listMine(Authentication auth) {
        return signupService.listMine(auth.getName()).stream()
                .map(SignupResponse::from)
                .toList();
    }

    // C4 (owner or admin): one entry; anyone else gets 403 (rule C, checked in the service)
    @GetMapping("/api/entry/{id}")
    public SignupResponse get(@PathVariable Long id, Authentication auth) {
        return SignupResponse.from(signupService.find(id, auth.getName(), isAdmin(auth)));
    }

    // C5 (owner only): change the team; 200 with the updated entry
    @PutMapping("/api/entry/{id}")
    public SignupResponse update(@PathVariable Long id, @Valid @RequestBody SignupRequest req, Authentication auth) {
        return SignupResponse.from(signupService.update(id, auth.getName(), req.association()));
    }

    // C6 (owner or admin): leave the event; 204 with no body, and the event gets its spot back
    @DeleteMapping("/api/entry/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        signupService.delete(id, auth.getName(), isAdmin(auth));
    }

    // the token's "role" claim became the authority ROLE_ADMIN or ROLE_USER (SecurityConfig's converter)
    private static boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
