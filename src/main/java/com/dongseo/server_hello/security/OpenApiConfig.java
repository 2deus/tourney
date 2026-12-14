package com.dongseo.server_hello.security;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

// Swagger UI (/swagger-ui.html): describes how to log in, so its "Authorize" button works.
// paste the accessToken from A2 there (without "Bearer "); Swagger then sends "Authorization: Bearer <token>".
// every endpoint is marked as needing the token, except the ones annotated with an empty
// @SecurityRequirements (A1, A2 and the public reads), which matches SecurityConfig
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Tourney API", version = "1.0",
                description = "Game tournaments: admins manage events, players sign up for them (entries)."),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
