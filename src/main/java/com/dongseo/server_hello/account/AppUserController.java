package com.dongseo.server_hello.account;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AppUserController {
    private final AppUserService appUserService;
    public AppUserController(AppUserService appUserService) { this.appUserService = appUserService; }

    @SecurityRequirements()     // public: no padlock in Swagger
    @PostMapping("/api/auth/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public AppUserResponse signup(@Valid @RequestBody RegisterRequest req) {
        return AppUserResponse.from(
                appUserService.signup(req.username(), req.password()));
    }

    @SecurityRequirements()     // public: no padlock in Swagger
    @PostMapping("/api/auth/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest req) {
        return appUserService.login(req.username(), req.password());
    }
}
