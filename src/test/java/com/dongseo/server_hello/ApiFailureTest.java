package com.dongseo.server_hello;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// for the whole app (security, controllers, ApiExceptionHandler, JPA, etc.) through MockMvc.
// the "test" profile swaps MySQL for an in-memory H2 filled from reset.sql (application-test.properties).
// @Transactional rolls every test back, so each test starts from the reset.sql data.
//
// the event and entry endpoints have no controllers yet (Phase C), but security answers before a
// controller is ever looked up, so 401 and 403 can already be tested on their URLs
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApiFailureTest {

    @Autowired
    private MockMvc mvc;

    // logs in through A2 like a real client and returns the header to send.
    // class passwords: name + 1234
    private String bearer(String username) throws Exception {
        String body = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "username": "%s", "password": "%s1234" }
                                """.formatted(username, username)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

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
    void invalidSignupIs400() throws Exception {                // R7 #7: validation fails -> 400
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

    // ---------- 403: rule D ----------

    @Test
    void userCreatingEventIs403() throws Exception {            // R7 #4: rule D on P1
        mvc.perform(post("/api/event")
                        .header("Authorization", bearer("loop"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("admin role required"));
    }

    @Test
    void userDeletingEventIs403() throws Exception {            // rule D on P5
        mvc.perform(delete("/api/event/1")
                        .header("Authorization", bearer("back")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("admin role required"));
    }

    // ---------- P1, P2, P3: events ----------

    @Test
    void adminCreatingEventIs201() throws Exception {           // P1: the same kind of request, as admin
        mvc.perform(post("/api/event")
                        .header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Spring Cup", "game": "CS1.6", "spotsLeft": 10,
                                  "teamA": "navi", "teamB": "faze",
                                  "startTime": "2027-03-01T10:00:00", "endTime": "2027-03-01T18:00:00" }
                                """))
                .andExpect(status().isCreated())
                // the exact id depends on which tests ran before: auto-increment numbers are not rolled back
                .andExpect(header().string("Location", matchesPattern("/api/event/\\d+")))
                .andExpect(jsonPath("$.teamB").value("faze"));
    }

    @Test
    void invalidEventIs400() throws Exception {                 // P1: validation, one entry per broken field
        mvc.perform(post("/api/event")
                        .header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": " ", "game": "CS1.6", "spotsLeft": 10, "teamA": "navi",
                                  "startTime": "2027-03-01T18:00:00", "endTime": "2027-03-01T10:00:00" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("request has invalid fields"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(3))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')].message").value("name is required"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'teamsComplete')].message")
                        .value("teamA and teamB must both be set or both be empty"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'timeRangeValid')].message")
                        .value("startTime must be before endTime"));
    }

    @Test
    void listEventsIsPublicAndSorted() throws Exception {       // P2: no token needed, soonest first
        mvc.perform(get("/api/event"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].name").value("Duel Night"))           // 18 Dec, before the 20 Dec cup
                .andExpect(jsonPath("$[0].spotsLeft").value(0));
    }

    @Test
    void gameFilterIgnoresCase() throws Exception {             // P2: ?game=cs1.6 finds "CS1.6"
        mvc.perform(get("/api/event").param("game", "cs1.6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void gameFilterWithNoMatchIs200AndEmpty() throws Exception {    // P2: nothing found is not an error
        mvc.perform(get("/api/event").param("game", "chess"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void blankGameFilterIs400() throws Exception {              // P2: bad filter
        mvc.perform(get("/api/event").param("game", "  "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("game filter must be 1 to 50 characters"));
    }

    @Test
    void missingEventIs404() throws Exception {                 // P3
        mvc.perform(get("/api/event/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("event 99 not found"));
    }

    // ---------- P4, P5: change and delete events ----------

    // a valid P4 body for event 3 (Aim Arena, no teams): renamed, with more spots
    private static final String AIM_ARENA_RENAMED = """
            { "name": "Aim Arena XL", "game": "CS1.6", "spotsLeft": 40,
              "startTime": "2027-01-09T12:00:00", "endTime": "2027-01-09T18:00:00" }
            """;

    @Test
    void adminReplacingEventIs200() throws Exception {          // P4: every field replaced
        mvc.perform(put("/api/event/3")
                        .header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AIM_ARENA_RENAMED))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Aim Arena XL"))
                .andExpect(jsonPath("$.spotsLeft").value(40));

        mvc.perform(get("/api/event/3"))                        // and P3 sees the change
                .andExpect(jsonPath("$.endTime").value("2027-01-09T18:00:00"));
    }

    @Test
    void userReplacingEventIs403() throws Exception {           // rule D on P4
        mvc.perform(put("/api/event/3")
                        .header("Authorization", bearer("loop"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AIM_ARENA_RENAMED))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("admin role required"));
    }

    @Test
    void replacingMissingEventIs404() throws Exception {        // P4
        mvc.perform(put("/api/event/99")
                        .header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AIM_ARENA_RENAMED))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("event 99 not found"));
    }

    @Test
    void replacingWithBadBodyIs400() throws Exception {         // P4 uses the same validation as P1
        mvc.perform(put("/api/event/3")
                        .header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Aim Arena", "game": "CS1.6", "spotsLeft": -5,
                                  "startTime": "2027-01-09T12:00:00", "endTime": "2027-01-09T16:00:00" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("spotsLeft"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("spotsLeft must be 0 or more"));
    }

    @Test
    void changingTeamsOfEventWithEntriesIs409() throws Exception {  // P4: loop and back already picked navi/vitality
        mvc.perform(put("/api/event/1")
                        .header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Winter Cup", "game": "CS1.6", "spotsLeft": 8,
                                  "teamA": "faze", "teamB": "g2",
                                  "startTime": "2026-12-20T10:00:00", "endTime": "2026-12-20T18:00:00" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("event 1 has entries, so its teams cannot change"));
    }

    @Test
    void deleteEventWithEntriesIs409() throws Exception {       // R7 #6: P5 while the event has children
        mvc.perform(delete("/api/event/1")
                        .header("Authorization", bearer("admin")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("event 1 still has entries"));
    }

    @Test
    void deleteEmptyEventIs204() throws Exception {             // P5: create one with P1, delete it, P3 then 404s
        String admin = bearer("admin");
        String location = mvc.perform(post("/api/event")
                        .header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(AIM_ARENA_RENAMED))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");   // e.g. /api/event/4

        mvc.perform(delete(location)
                        .header("Authorization", admin))
                .andExpect(status().isNoContent());

        mvc.perform(get(location))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteMissingEventIs404() throws Exception {           // P5
        mvc.perform(delete("/api/event/99")
                        .header("Authorization", bearer("admin")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("event 99 not found"));
    }
}
