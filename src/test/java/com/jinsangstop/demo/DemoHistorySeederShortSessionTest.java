package com.jinsangstop.demo;

import com.jinsangstop.support.TestDataCleaner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"jinsangstop.demo.seed-enabled=true", "jinsangstop.training.max-turns=6"})
class DemoHistorySeederShortSessionTest {

	@Autowired
	MockMvc mockMvc;
	@Autowired
	JdbcTemplate jdbcTemplate;
	@Autowired
	DemoHistorySeeder seeder;

	@BeforeEach
	void setUp() {
		TestDataCleaner.clearUserData(jdbcTemplate);
	}

	@Test
	@DisplayName("턴 상한을 줄인 시연 모드에서도 성공 기록은 상한보다 적은 턴, 실패 기록은 상한 턴이다")
	void fitsShortLimit() throws Exception {
		seeder.run(null);

		MockHttpSession session = (MockHttpSession) mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"loginId\":\"demo\",\"password\":\"demo-pass-1234\"}"))
				.andExpect(status().isOk()).andReturn().getRequest().getSession(false);

		mockMvc.perform(get("/api/growth-records").session(session).param("cardId", "1").param("intensity", "1"))
				.andExpect(jsonPath("$.points[*].turns", contains(6, 6, 5, 5, 4, 3)));
	}
}
