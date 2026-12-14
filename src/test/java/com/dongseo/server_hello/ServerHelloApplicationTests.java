package com.dongseo.server_hello;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")     // H2 + test key from application-test.properties
class ServerHelloApplicationTests {

	@Test
	void contextLoads() {
	}

}
