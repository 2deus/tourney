package com.dongseo.server_hello.account;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import com.dongseo.server_hello.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

// A1 sign-up, A2 login, and how a request proves who it is (401s). Setup (H2 + reset.sql, rollback, bearer()) is in ApiTestBase
class AuthApiTest extends ApiTestBase {

    // ---------- A1: sign up ----------

    @Test
    void signupIs201() throws Exception {                       // A1: success
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "username": "newplayer", "password": "longenough1" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("newplayer"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());   // never send the hash back
    }

    @Test
    void takenUsernameIs409() throws Exception {                // A1: 409
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "username": "loop", "password": "longenough1" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("username loop is taken"));
    }

    @Test
    void invalidSignupIs400() throws Exception {                // A1: validation fails -> 400
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "username": "Loop!", "password": "longenough1" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("request has invalid fields"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("username"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("username must be 3 to 20 lowercase letters or digits"));
    }

    // ---------- A2: log in ----------

    @Test
    void wrongPasswordIs401() throws Exception {                // A2: 401
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "username": "loop", "password": "wrongpass" }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("wrong username or password"));
    }

    @Test
    void everySampleAccountCanLogIn() throws Exception {        // the BCrypt hashes in reset.sql match <name>1234
        for (String username : new String[] { "admin", "loop", "back", "127" }) {
            bearer(username);                                   // fails unless A2 answers 200
        }
    }

    // ---------- 401: no login, bad token, HTTP Basic ----------

    @Test
    void noLoginIs401() throws Exception {                      // R7 #5: no token (P5 without a login)
        mvc.perform(delete("/api/event/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("login required"));
    }

    @Test
    void badTokenIs401() throws Exception {                     // a token we did not sign, or one that expired
        mvc.perform(get("/api/entry/mine")
                        .header("Authorization", "Bearer not.a.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("token is invalid or expired"));
    }

    @Test
    void basicLoginIsNoLongerAccepted() throws Exception {      // correct password, but HTTP Basic is gone
        String basic = "Basic " + Base64.getEncoder()
                .encodeToString("loop:loop1234".getBytes(StandardCharsets.UTF_8));

        mvc.perform(get("/api/entry/mine")
                        .header("Authorization", basic))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("login required"));
    }
}
