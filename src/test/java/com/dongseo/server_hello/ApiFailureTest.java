package com.dongseo.server_hello;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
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
// @Transactional rolls every test back, so each test starts from the reset.sql data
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

    // ---------- step 8 (noLoginIs401 and userCreatingRoomIs403 are also R7 #5 and #4) ----------

    @Test
    void noLoginIs401() throws Exception {                      // R7 #5: no token
        mvc.perform(delete("/api/rooms/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("login required"));
    }

    @Test
    void userCreatingRoomIs403() throws Exception {             // R7 #4: rule D
        mvc.perform(post("/api/rooms")
                        .header("Authorization", bearer("mina"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Test Room", "capacity": 5 }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("admin role required"));
    }

    @Test
    void adminCreatingRoomIs201() throws Exception {            // the same request, as admin
        mvc.perform(post("/api/rooms")
                        .header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Test Room", "capacity": 5 }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.name").value("Test Room"));
    }

    // ---------- lab H2: R7 fails ----------

    @Test
    void overlapIs409() throws Exception {                      // R7 #1: rule A
        mvc.perform(post("/api/rooms/1/reservations")
                        .header("Authorization", bearer("omar"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "startTime": "2026-10-06T10:30:00", "endTime": "2026-10-06T11:30:00" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("room 1 is already booked for that time"));
    }

    @Test
    void endBeforeStartIs400() throws Exception {               // R7 #2: rule B
        mvc.perform(post("/api/rooms/1/reservations")
                        .header("Authorization", bearer("mina"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "startTime": "2026-12-01T11:00:00", "endTime": "2026-12-01T10:00:00" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("request has invalid fields"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("startTime must be before endTime"));
    }

    @Test
    void anotherUsersReservationIs403() throws Exception {      // R7 #3: rule C
        mvc.perform(get("/api/reservations/1")
                        .header("Authorization", bearer("omar")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("reservation 1 belongs to another user"));
    }

    @Test
    void deleteRoomWithReservationsIs409() throws Exception {   // R7 #6: P5, room has children
        mvc.perform(delete("/api/rooms/1")
                        .header("Authorization", bearer("admin")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("room 1 has reservations"));
    }

    @Test
    void missingFieldIs400() throws Exception {                 // R7 #7: validation
        mvc.perform(post("/api/rooms/1/reservations")
                        .header("Authorization", bearer("mina"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "startTime": "2026-12-01T10:00:00" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("request has invalid fields"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("endTime"));
    }

    // ---------- done early ----------

    @Test
    void wrongPasswordIs401() throws Exception {                // A2: 401
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "username": "mina", "password": "wrongpass" }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("wrong username or password"));
    }

    // ---------- A5: JWT is the only way in ----------

    @Test
    void badTokenIs401() throws Exception {                     // a token we did not sign, or one that expired
        mvc.perform(get("/api/reservations/mine")
                        .header("Authorization", "Bearer not.a.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("token is invalid or expired"));
    }

    @Test
    void basicLoginIsNoLongerAccepted() throws Exception {      // correct password, but HTTP Basic is gone
        String basic = "Basic " + Base64.getEncoder()
                .encodeToString("mina:mina1234".getBytes(StandardCharsets.UTF_8));

        mvc.perform(get("/api/reservations/mine")
                        .header("Authorization", basic))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("login required"));
    }

    @Test
    void userTokenCannotDeleteRoom() throws Exception {         // rule D on DELETE, with a real token
        mvc.perform(delete("/api/rooms/3")
                        .header("Authorization", bearer("omar")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("admin role required"));
    }

    @Test
    void missingReservationIs404() throws Exception {
        mvc.perform(get("/api/reservations/99")
                        .header("Authorization", bearer("omar")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("reservation 99 not found"));
    }

    // ---------- bugfixes: empty lists, bad filter, fetch joins ----------

    @Test
    void searchWithNoMatchIs200AndEmpty() throws Exception {    // P2: nothing found is not 404
        mvc.perform(get("/api/rooms?minCapacity=999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void negativeFilterIs400() throws Exception {               // P2: bad filter
        mvc.perform(get("/api/rooms?minCapacity=-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("request has invalid parameters"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("minCapacity"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("minCapacity must be 0 or more"));
    }

    @Test
    void mineWithNoneIs200AndEmpty() throws Exception {         // C3: admin owns no reservations
        mvc.perform(get("/api/reservations/mine")
                        .header("Authorization", bearer("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void roomReservationsCarryRoomAndOwner() throws Exception { // C2: room name and owner come from the JOIN FETCH
        mvc.perform(get("/api/rooms/1/reservations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].demoName").value("Seminar A"))
                .andExpect(jsonPath("$[0].owner").value("mina"));
    }
}
