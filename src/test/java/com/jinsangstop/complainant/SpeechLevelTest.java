package com.jinsangstop.complainant;

import com.jinsangstop.card.domain.CardScene;
import com.jinsangstop.card.domain.ScenarioCard;
import com.jinsangstop.card.domain.SceneFlow;
import com.jinsangstop.complainant.safety.AbsoluteLineList;
import com.jinsangstop.complainant.safety.OutputChecker;
import com.jinsangstop.inference.InferenceClient;
import com.jinsangstop.intensity.domain.Intensity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 1단계 말씨 검사와, 말씨를 어겼을 때 한 번만 다시 뽑는 연기 동작(backend#24). */
class SpeechLevelTest {

	@ParameterizedTest
	@DisplayName("존댓말로 끝나는 대사는 통과한다 — 2026-12-17 실측 대사")
	@ValueSource(strings = {
			"아니 근데, 쉰내 나는 도시락 먹어서 배 아픈 건 어떡하라는 거예요? 죄송하다는 말부터 하셔야죠.",
			"알았어요. 그럼 카드 내역 봐 주세요. 빨리 끝내 줘야 해요.",
			"거참, 이제 와서 그러시네요. 영수증은 없습니다.",
			"하, 그럼 어떻게 해야 합니까?",
	})
	void politeLines(String line) {
		assertThat(SpeechLevel.isPolite(line)).isTrue();
	}

	@ParameterizedTest
	@DisplayName("반말 어미가 한 문장이라도 있으면 걸린다 — 2026-12-17 실측 대사")
	@ValueSource(strings = {
			"아니 근데, 내가 여기 단골인데 그러네? 다른 지점은 그냥 해 줬는데.",
			"하, 그럼 내가 어떻게 해야 해요? 카드 결제 내역이라도 봐 줘야지.",
			"사과는커녕 먼저 환불이요? 영수증 없는데 어떻게 하라는 거야?",
	})
	void impoliteLines(String line) {
		assertThat(SpeechLevel.isPolite(line)).isFalse();
	}

	@Test
	@DisplayName("짧은 말머리 감탄과 부호만 있는 조각은 검사하지 않는다")
	void interjections() {
		assertThat(SpeechLevel.isPolite("하. 거참! 그게 말이 돼요?")).isTrue();
	}

	// --- 연기 재시도 ---

	private final InferenceClient inference = mock(InferenceClient.class);
	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private final ComplainantActor actor = new ComplainantActor(inference, new ComplainantPromptAssembler(jsonMapper),
			new OutputChecker(new AbsoluteLineList(new ClassPathResource("safety/absolute-lines.txt"))), jsonMapper,
			0.7, 200, 0.8, 20, 0.0, 0.5);

	private static String reply(String line) {
		return "{\"판정\":\"미달\",\"판정근거\":\"사과가 빠졌어요.\",\"대사\":\"" + line + "\"}";
	}

	private ComplainantActor.ComplainantReply act(Intensity intensity) {
		ScenarioCard card = mock(ScenarioCard.class);
		when(card.getComplainantRoleName()).thenReturn("손님");
		when(card.getHardTurnLimit()).thenReturn(10);
		CardScene scene = mock(CardScene.class);
		when(scene.getSceneOrder()).thenReturn(1);
		when(scene.getTitle()).thenReturn("불만");
		when(scene.getPassCondition()).thenReturn("사과한다");
		SceneFlow flow = SceneFlow.of(card, List.of(scene));
		return actor.reply(card, intensity, flow, List.of(), 1, "영수증 없으면 안 돼요", 100L, 1);
	}

	@Test
	@DisplayName("1단계에서 반말이 섞이면 한 번 다시 뽑아 존댓말 대사를 쓴다")
	void retriesImpoliteOnce() {
		when(inference.complete(any())).thenReturn(reply("그냥 해 줘야지."), reply("그냥 해 주셔야죠."));

		ComplainantActor.ComplainantReply result = act(Intensity.LEVEL_1);

		assertThat(result.line()).isEqualTo("그냥 해 주셔야죠.");
		assertThat(result.attempts()).isEqualTo(2);
		// 두 번째 요청에는 어긴 응답과 고침 요청이 붙는다
		org.mockito.ArgumentCaptor<InferenceClient.ChatRequest> captor =
				org.mockito.ArgumentCaptor.forClass(InferenceClient.ChatRequest.class);
		verify(inference, times(2)).complete(captor.capture());
		List<InferenceClient.Message> second = captor.getAllValues().get(1).messages();
		assertThat(second.get(second.size() - 2).role()).isEqualTo("assistant");
		assertThat(second.getLast().content()).isEqualTo(ComplainantActor.SPEECH_LEVEL_CORRECTION);
		assertThat(captor.getAllValues().get(0).messages()).hasSize(second.size() - 2);
	}

	@Test
	@DisplayName("다시 뽑아도 반말이면 그 대사를 그대로 쓴다 — 말씨 때문에 세션을 끝내지 않는다")
	void acceptsAfterRetry() {
		when(inference.complete(any())).thenReturn(reply("그냥 해 줘야지."), reply("빨리 해 줘."));

		assertThat(act(Intensity.LEVEL_1).line()).isEqualTo("빨리 해 줘.");
		verify(inference, times(2)).complete(any());
	}

	@Test
	@DisplayName("2단계부터는 반말이어도 다시 뽑지 않는다")
	void noRetryAboveLevel1() {
		when(inference.complete(any())).thenReturn(reply("그냥 해 줘."));

		assertThat(act(Intensity.LEVEL_2).line()).isEqualTo("그냥 해 줘.");
		verify(inference, times(1)).complete(any());
	}
}
