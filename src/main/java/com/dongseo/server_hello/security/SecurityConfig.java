package com.dongseo.server_hello.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.security.config.http.SessionCreationPolicy.STATELESS;

@Configuration
public class SecurityConfig {
    private final ApiAccessDeniedHandler accessDeniedHandler;

    public SecurityConfig(ApiAccessDeniedHandler accessDeniedHandler) {
        this.accessDeniedHandler = accessDeniedHandler;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") String origins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(origins.split(",")));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setExposedHeaders(List.of("Location"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ApiAuthenticationEntryPoint entryPoint) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)                              // no browser forms/cookies = no CSRF
            .sessionManagement(s -> s
                    .sessionCreationPolicy(STATELESS))                          // no session = must log in each time
            // first match wins, so the order matters: specific rules above general ones
            .authorizeHttpRequests(auth -> auth
                    // A1, A2, API docs, error page and the client page: open to anyone
                    .requestMatchers(POST,   "/api/auth/signup").permitAll()
                    .requestMatchers(POST,   "/api/auth/login").permitAll()
                    .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html", "/error").permitAll()
                    .requestMatchers(GET,    "/", "/index.html", "/app.js").permitAll()

                    // C3, C4: reading entries needs a login (who may read which one is rule C in the service)
                    .requestMatchers(GET,    "/api/entry/**").authenticated()
                    .requestMatchers(GET,    "/api/reservations/**").authenticated()    // TODO: remove

                    // P2, P3, C2: every other read is public
                    .requestMatchers(GET,    "/api/**").permitAll()

                    // rule D: only ADMIN creates, changes or deletes events (P1, P4, P5).
                    // "/api/event/*" is exactly one segment, so C1 (POST /api/event/{id}/entry) is not caught here
                    .requestMatchers(POST,   "/api/event").hasRole("ADMIN")
                    .requestMatchers(PUT,    "/api/event/*").hasRole("ADMIN")
                    .requestMatchers(DELETE, "/api/event/*").hasRole("ADMIN")
                    .requestMatchers(POST,   "/api/rooms").hasRole("ADMIN")             // TODO: remove
                    .requestMatchers(PUT,    "/api/rooms/*").hasRole("ADMIN")           // TODO: remove
                    .requestMatchers(DELETE, "/api/rooms/*").hasRole("ADMIN")           // TODO: remove

                    // C1, C5, C6 and anything else: any logged-in account
                    .anyRequest().authenticated())
            // the only way to log in: "Authorization: Bearer <token from A2>"
            .oauth2ResourceServer(o -> o
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                    .authenticationEntryPoint(entryPoint)                       // missing or bad token = 401
                    .accessDeniedHandler(accessDeniedHandler))                  // valid token, wrong role = 403
            .exceptionHandling(e -> e
                    .authenticationEntryPoint(entryPoint)                       // no login = 401
                    .accessDeniedHandler(accessDeniedHandler));                 // wrong role = 403
        return http.build();
    }

    @Bean
    public SecretKey jwtKey(@Value("${app.jwt.secret}") String secret) {
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtKey) {
        return NimbusJwtDecoder.withSecretKey(jwtKey)
                .macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();

        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }
}
