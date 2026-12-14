package com.dongseo.server_hello.signup;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.dongseo.server_hello.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

// C1-C6 (entries, called Signup in code), rules A, B and C. Setup (H2 + reset.sql, rollback, bearer()) is in ApiTestBase
class SignupApiTest extends ApiTestBase {

    // ---------- C1: sign up for an event (rules A and B) ----------

    @Test
    void signupIs201AndTakesASpot() throws Exception {          // C1: 127 joins Winter Cup (8 spots left)
        mvc.perform(post("/api/event/1/entry")
                        .header("Authorization", bearer("127"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "association": "NAVI" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/api/entry/\\d+")))
                .andExpect(jsonPath("$.eventId").value(1))
                .andExpect(jsonPath("$.owner").value("127"))
                .andExpect(jsonPath("$.association").value("navi"));    // case ignored, stored as the event spells it

        mvc.perform(get("/api/event/1"))
                .andExpect(jsonPath("$.spotsLeft").value(7));           // one spot taken
    }

    @Test
    void fullEventIs409() throws Exception {                    // R7 #1: rule A, Duel Night has 0 spots
        mvc.perform(post("/api/event/2/entry")
                        .header("Authorization", bearer("127")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("no more spots left in the tournament"));
    }

    @Test
    void wrongTeamIs400() throws Exception {                    // R7 #2: rule B, Winter Cup is navi vs vitality
        mvc.perform(post("/api/event/1/entry")
                        .header("Authorization", bearer("127"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "association": "faze" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("entry must match either team listed in the event"));

        mvc.perform(get("/api/event/1"))
                .andExpect(jsonPath("$.spotsLeft").value(8));           // a refused sign-up takes nothing
    }

    @Test
    void noTeamForTeamEventIs400() throws Exception {           // rule B: a team event needs a team
        mvc.perform(post("/api/event/1/entry")
                        .header("Authorization", bearer("127")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("entry must match either team listed in the event"));
    }

    @Test
    void teamForTeamlessEventIs400() throws Exception {         // rule B: Aim Arena has no teams
        mvc.perform(post("/api/event/3/entry")
                        .header("Authorization", bearer("127"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "association": "navi" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("entry must match either team listed in the event"));
    }

    @Test
    void ownerAlwaysComesFromTheToken() throws Exception {      // an "owner" in the body is ignored
        mvc.perform(post("/api/event/3/entry")
                        .header("Authorization", bearer("127"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "owner": "loop" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.owner").value("127"))
                .andExpect(jsonPath("$.association").doesNotExist());
    }

    @Test
    void signupForMissingEventIs404() throws Exception {        // C1
        mvc.perform(post("/api/event/99/entry")
                        .header("Authorization", bearer("127")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("event 99 not found"));
    }

    @Test
    void signupWithoutLoginIs401() throws Exception {           // C1 needs a token
        mvc.perform(post("/api/event/3/entry"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("login required"));
    }

    // ---------- C2, C3: lists ----------

    @Test
    void eventEntriesArePublic() throws Exception {             // C2: no token, oldest first, owner and event filled in
        mvc.perform(get("/api/event/1/entry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].owner").value("loop"))
                .andExpect(jsonPath("$[0].association").value("navi"))
                .andExpect(jsonPath("$[1].owner").value("back"))
                .andExpect(jsonPath("$[1].eventName").value("Winter Cup"));
    }

    @Test
    void entriesOfMissingEventIs404() throws Exception {        // C2: no such event is not the same as no entries
        mvc.perform(get("/api/event/99/entry"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("event 99 not found"));
    }

    @Test
    void mineListsOnlyMyEntries() throws Exception {            // C3: loop owns sign-ups 1-3
        mvc.perform(get("/api/entry/mine")
                        .header("Authorization", bearer("loop")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[?(@.owner != 'loop')]").isEmpty());
    }

    @Test
    void mineWithNoneIs200AndEmpty() throws Exception {         // C3: 127 owns nothing
        mvc.perform(get("/api/entry/mine")
                        .header("Authorization", bearer("127")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // ---------- C4: one entry (rule C) ----------

    @Test
    void ownerReadsOwnEntry() throws Exception {                // C4: loop reads sign-up 1
        mvc.perform(get("/api/entry/1")
                        .header("Authorization", bearer("loop")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.eventId").value(1))
                .andExpect(jsonPath("$.owner").value("loop"));
    }

    @Test
    void anotherUsersEntryIs403() throws Exception {            // R7 #3: rule C, back reads loop's sign-up
        mvc.perform(get("/api/entry/1")
                        .header("Authorization", bearer("back")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("entry 1 belongs to another user"));
    }

    @Test
    void adminReadsAnyEntry() throws Exception {                // C4: admin may read every entry
        mvc.perform(get("/api/entry/1")
                        .header("Authorization", bearer("admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner").value("loop"));
    }

    @Test
    void missingEntryIs404() throws Exception {                 // C4: 404 comes before rule C
        mvc.perform(get("/api/entry/99")
                        .header("Authorization", bearer("back")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("entry 99 not found"));
    }

    @Test
    void readingEntryWithoutLoginIs401() throws Exception {     // C4 needs a token
        mvc.perform(get("/api/entry/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("login required"));
    }
}
