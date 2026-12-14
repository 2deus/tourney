package com.dongseo.server_hello;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// shared setup for the API tests (AuthApiTest, EventApiTest, SignupApiTest).
// they test the whole app (security, controllers, ApiExceptionHandler, JPA) through MockMvc.
// the "test" profile swaps MySQL for an in-memory H2 filled from reset.sql (application-test.properties).
// @Transactional rolls every test back, so each test starts from the reset.sql data.
// every subclass inherits this exact configuration, so Spring starts the app once and reuses it for all of them
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class ApiTestBase {

    @Autowired
    protected MockMvc mvc;

    // logs in through A2 like a real client and returns the header to send.
    // class passwords: name + 1234
    protected String bearer(String username) throws Exception {
        String body = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "username": "%s", "password": "%s1234" }
                                """.formatted(username, username)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }
}
