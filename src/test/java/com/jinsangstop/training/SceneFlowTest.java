package com.jinsangstop.training;

import com.jinsangstop.inference.InferenceClient;
import com.jinsangstop.scoring.AttitudeScorer;
import com.jinsangstop.support.TestDataCleaner;
import com.jinsangstop.voice.VoiceClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 장면 흐름 — 통과하면 다음 장면, 미달·동문서답이면 같은 장면, 마지막 장면 통과가 진정 종료.
 * 시작 응답의 장면 목록·첫 마디, 턴별 판정·근거·조언 저장도 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SceneFlowTest {

	private static final String OPENING = "저기요! 이거 상했잖아요.";
	private static final String SCORE = """
			{"정서안정": {"점수": 4, "근거": "차분했다."}, "공감인정": {"점수": 2, "근거": "인정이 짧았다."}, "경계설정": {"점수": 4, "근거": "분명했다."}, "조언": "손님의 불편을 먼저 구체적으로 짚어 보세요."}""";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private VoiceClient voiceClient;

	@MockitoBean
	private InferenceClient inferenceClient;

	/** 다음 연기 응답의 판정 */
	private final AtomicReference<String> nextJudgement = new AtomicReference<>("미달");

	@BeforeEach
	void setUp() {
		TestDataCleaner.clearUserData(jdbcTemplate);
		TestDataCleaner.seedScenes(jdbcTemplate, 1L, OPENING);
		nextJudgement.set("미달");
		when(voiceClient.isReady()).thenReturn(true);
		when(inferenceClient.isReady()).thenReturn(true);
		when(voiceClient.transcribe(any(), anyString(), any())).thenReturn("죄송합니다 손님");
		when(voiceClient.synthesize(anyString(), any())).thenReturn("RIFF".getBytes());
		doAnswer(invocation -> {
			InferenceClient.ChatRequest request = invocation.getArgument(0);
			if (request.slot() == AttitudeScorer.SCORING_SLOT) {
				return SCORE;
			}
			String judgement = nextJudgement.get();
			return "{\"판정\": \"%s\", \"판정근거\": \"%s 근거예요.\", \"대사\": \"%s 대사예요.\"}"
					.formatted(judgement, judgement, judgement);
		}).when(inferenceClient).complete(any());
	}

	@AfterEach
	void tearDown() {
		TestDataCleaner.clearUserData(jdbcTemplate);
	}

	@Test
	@DisplayName("시작 응답에 장면 목록(통과 조건 없이)·현재 장면·첫 마디와 합성 음성이 온다")
	void startCarriesScenesAndOpening() throws Exception {
		MockHttpSession user = signup("scene01");
		mockMvc.perform(post("/api/training-sessions").session(user)
						.contentType(MediaType.APPLICATION_JSON).content("{\"cardId\":1,\"intensity\":1}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.scenes.length()").value(3))
				.andExpect(jsonPath("$.scenes[1].title").value("현금 환불 고집"))
				.andExpect(jsonPath("$.scenes[1].mood").value("angry"))
				.andExpect(jsonPath("$.scenes[0].passCondition").doesNotExist())
				.andExpect(jsonPath("$.currentScene").value(1))
				.andExpect(jsonPath("$.openingLine").value(OPENING))
				.andExpect(jsonPath("$.openingAudio").isNotEmpty())
				.andExpect(jsonPath("$.openingAudioContentType").value("audio/wav"));
		verify(voiceClient).synthesize(org.mockito.ArgumentMatchers.eq(OPENING), any());
	}

	@Test
	@DisplayName("통과하면 다음 장면, 미달·동문서답이면 그대로, 마지막 장면 통과가 진정 종료다")
	void scenesAdvanceOnPass() throws Exception {
		MockHttpSession user = signup("scene01");
		long sessionId = start(user);

		submitTurn(user, sessionId)
				.andExpect(jsonPath("$.kind").value("TURN"))
				.andExpect(jsonPath("$.judgement").value("NOT_YET"))
				.andExpect(jsonPath("$.judgementReason").value("미달 근거예요."))
				.andExpect(jsonPath("$.sceneOrder").value(1))
				.andExpect(jsonPath("$.sceneAdvanced").value(false));

		nextJudgement.set("통과");
		submitTurn(user, sessionId)
				.andExpect(jsonPath("$.judgement").value("PASSED"))
				.andExpect(jsonPath("$.sceneOrder").value(2))
				.andExpect(jsonPath("$.sceneAdvanced").value(true))
				.andExpect(jsonPath("$.calmed").value(false))
				.andExpect(jsonPath("$.sessionStatus").value("IN_PROGRESS"));

		nextJudgement.set("동문서답");
		submitTurn(user, sessionId)
				.andExpect(jsonPath("$.judgement").value("OFF_TOPIC"))
				.andExpect(jsonPath("$.sceneOrder").value(2))
				.andExpect(jsonPath("$.sceneAdvanced").value(false));

		nextJudgement.set("통과");
		submitTurn(user, sessionId).andExpect(jsonPath("$.sceneOrder").value(3));
		submitTurn(user, sessionId)
				.andExpect(jsonPath("$.judgement").value("PASSED"))
				.andExpect(jsonPath("$.calmed").value(true))
				.andExpect(jsonPath("$.sceneAdvanced").value(false))
				.andExpect(jsonPath("$.sessionStatus").value("CALMED"))
				.andExpect(jsonPath("$.turnsToCalm").value(5));

		List<Map<String, Object>> turns = jdbcTemplate.queryForList(
				"SELECT scene_order, judgement, judgement_reason, calmed FROM utterance_turn WHERE session_id = ? ORDER BY turn_number",
				sessionId);
		assertThat(turns).extracting(r -> r.get("scene_order")).containsExactly(1, 1, 2, 2, 3);
		assertThat(turns).extracting(r -> r.get("judgement"))
				.containsExactly("NOT_YET", "PASSED", "OFF_TOPIC", "PASSED", "PASSED");
		assertThat(turns.getFirst().get("judgement_reason")).isEqualTo("미달 근거예요.");
	}

	@Test
	@DisplayName("연기 프롬프트 — 시스템에 장면 흐름과 첫 마디, 직원 발화 앞에 그 턴의 장면 머리말이 붙고 이전 판정이 기록으로 들어간다")
	void actingPromptCarriesScenes() throws Exception {
		MockHttpSession user = signup("scene01");
		long sessionId = start(user);
		nextJudgement.set("통과");
		submitTurn(user, sessionId).andExpect(status().isCreated());
		submitTurn(user, sessionId).andExpect(status().isCreated());

		ArgumentCaptor<InferenceClient.ChatRequest> captor = ArgumentCaptor.forClass(InferenceClient.ChatRequest.class);
		verify(inferenceClient, atLeastOnce()).complete(captor.capture());
		InferenceClient.ChatRequest second = captor.getAllValues().stream().filter(r -> r.slot() == 0).toList().get(1);
		List<InferenceClient.Message> messages = second.messages();
		assertThat(messages.get(0).content())
				.contains("[장면 흐름]", "1. 불만 터뜨리기", "직원이 넘어야 할 기준: 안 되는 것을 차분히 설명한다.", OPENING, "동문서답",
						"받아 적기 오류를 이유로", "[진상 연기 요령]");
		assertThat(messages.get(1).content())
				.isEqualTo("[현재 장면 1/3 · 불만 터뜨리기 | 이번 판정 기준: 불편을 먼저 인정한다.]\n직원: 죄송합니다 손님");
		assertThat(messages.get(2).content()).startsWith("{\"판정\":\"통과\"");
		assertThat(messages.get(3).content())
				.isEqualTo("[현재 장면 2/3 · 현금 환불 고집 | 이번 판정 기준: 안 되는 것을 차분히 설명한다.]\n직원: 죄송합니다 손님");
	}

	@Test
	@DisplayName("감정 — 미달이 이어지면 분노, 동문서답은 어리둥절, 통과는 누그러짐, 마지막 통과는 진정이고 목소리도 그에 맞춘다")
	void moodDrivesVoice() throws Exception {
		jdbcTemplate.update(
				"UPDATE scenario_card SET voice_pitch = -4, voice_formant = 0.85, voice_speed = 1.0, voice_intonation = 0.5 WHERE id = 1");
		MockHttpSession user = signup("scene01");
		long sessionId = start(user);
		ArgumentCaptor<com.jinsangstop.voice.VoiceStyle> styles =
				ArgumentCaptor.forClass(com.jinsangstop.voice.VoiceStyle.class);

		submitTurn(user, sessionId).andExpect(jsonPath("$.complainantMood").value("annoyed"));
		submitTurn(user, sessionId).andExpect(jsonPath("$.complainantMood").value("angry"));
		nextJudgement.set("동문서답");
		submitTurn(user, sessionId).andExpect(jsonPath("$.complainantMood").value("confused"));
		nextJudgement.set("통과");
		submitTurn(user, sessionId).andExpect(jsonPath("$.complainantMood").value("softening"));
		submitTurn(user, sessionId);
		submitTurn(user, sessionId).andExpect(jsonPath("$.complainantMood").value("calm"));

		// 첫 마디 + 6턴
		verify(voiceClient, org.mockito.Mockito.times(7)).synthesize(anyString(), styles.capture());
		List<com.jinsangstop.voice.VoiceStyle> all = styles.getAllValues();
		com.jinsangstop.voice.VoiceStyle annoyed = all.get(1);
		com.jinsangstop.voice.VoiceStyle angry = all.get(2);
		com.jinsangstop.voice.VoiceStyle calm = all.get(6);
		// 캐릭터 기본 음높이(-4) 위에 감정을 더한다
		assertThat(annoyed.pitchSemitones()).isEqualTo(-3.5);
		assertThat(angry.speed()).isGreaterThan(annoyed.speed());
		assertThat(angry.pitchSemitones()).isGreaterThan(annoyed.pitchSemitones());
		assertThat(angry.gainDb()).isGreaterThan(annoyed.gainDb());
		assertThat(calm.speed()).isLessThan(1.0);
		assertThat(calm.pitchSemitones()).isLessThan(-4.0);
		// 억양은 분노가 가장 출렁이고 진정이 가장 평탄하다. 음색은 캐릭터 고유값 그대로다
		assertThat(angry.intonation()).isGreaterThan(annoyed.intonation());
		assertThat(calm.intonation()).isLessThan(0.5);
		assertThat(all).allSatisfy(style -> assertThat(style.formantShift()).isEqualTo(0.85));
	}

	@Test
	@DisplayName("채점 조언이 턴에 저장되고 점수 조회·리포트에 나온다")
	void adviceIsStoredAndShown() throws Exception {
		MockHttpSession user = signup("scene01");
		long sessionId = start(user);
		submitTurn(user, sessionId)
				.andExpect(jsonPath("$.score.status").value("SCORED"))
				.andExpect(jsonPath("$.score.advice").value("손님의 불편을 먼저 구체적으로 짚어 보세요."));
		mockMvc.perform(get("/api/training-sessions/" + sessionId + "/turns/1/score").session(user))
				.andExpect(jsonPath("$.advice").value("손님의 불편을 먼저 구체적으로 짚어 보세요."));
		mockMvc.perform(post("/api/training-sessions/" + sessionId + "/abort").session(user)).andExpect(status().isOk());
		mockMvc.perform(get("/api/training-sessions/" + sessionId + "/report").session(user))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.turns[0].judgement").value("NOT_YET"))
				.andExpect(jsonPath("$.turns[0].judgementReason").value("미달 근거예요."))
				.andExpect(jsonPath("$.turns[0].sceneOrder").value(1))
				.andExpect(jsonPath("$.turns[0].score.advice").value("손님의 불편을 먼저 구체적으로 짚어 보세요."));
	}

	// ── 도우미 ───────────────────────────────────────────

	private MockHttpSession signup(String loginId) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
						.content("{\"loginId\":\"%s\",\"password\":\"password1234\",\"displayName\":\"테스터\"}".formatted(loginId)))
				.andExpect(status().isCreated()).andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private long start(MockHttpSession user) throws Exception {
		String body = mockMvc.perform(post("/api/training-sessions").session(user)
						.contentType(MediaType.APPLICATION_JSON).content("{\"cardId\":1,\"intensity\":1}"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return Long.parseLong(body.replaceAll(".*\"sessionId\":(\\d+).*", "$1"));
	}

	private ResultActions submitTurn(MockHttpSession user, long sessionId) throws Exception {
		return mockMvc.perform(post("/api/training-sessions/" + sessionId + "/turns").session(user)
				.contentType("audio/webm").content(new byte[]{1, 2, 3}));
	}
}
