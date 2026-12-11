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
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "jinsangstop.demo.seed-enabled=true")
class DemoHistorySeederTest {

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
	@DisplayName("시연 계정으로 로그인하면 실패 두 번 뒤 점점 빨리 진정한 성장 기록이 보이고, 다시 돌려도 중복되지 않는다")
	void seedsHistoryOnce() throws Exception {
		seeder.run(null);
		seeder.run(null);

		MockHttpSession session = (MockHttpSession) mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"loginId\":\"demo\",\"password\":\"demo-pass-1234\"}"))
				.andExpect(status().isOk()).andReturn().getRequest().getSession(false);

		mockMvc.perform(get("/api/growth-records").session(session).param("cardId", "1").param("intensity", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.points", hasSize(6)))
				.andExpect(jsonPath("$.points[*].calmed", contains(false, false, true, true, true, true)))
				.andExpect(jsonPath("$.points[5].turns").value(3));
		Integer users = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_account WHERE login_id = 'demo'", Integer.class);
		assertThat(users).isEqualTo(1);
	}
}
