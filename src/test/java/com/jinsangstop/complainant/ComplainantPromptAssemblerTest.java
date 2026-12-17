package com.jinsangstop.complainant;

import com.jinsangstop.card.domain.CardScene;
import com.jinsangstop.card.domain.ScenarioCard;
import com.jinsangstop.card.domain.SceneFlow;
import com.jinsangstop.intensity.domain.Intensity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 민원인 프롬프트 조립 — 소리 내어 읽힐 대사 쓰는 법이 시스템 프롬프트에 들어가는지 확인한다(이슈 #22). */
class ComplainantPromptAssemblerTest {

	private final ComplainantPromptAssembler assembler = new ComplainantPromptAssembler(JsonMapper.builder().build());

	/** 테스트용 장면 — 엔티티 생성자가 막혀 있어 프롬프트에 쓰이는 값만 돌려주는 목으로 만든다 */
	private static CardScene scene(int order) {
		CardScene scene = mock(CardScene.class);
		when(scene.getSceneOrder()).thenReturn(order);
		when(scene.getTitle()).thenReturn("장면" + order);
		when(scene.getComplainantBehavior()).thenReturn("환불을 요구한다");
		when(scene.getPassCondition()).thenReturn("불편을 먼저 인정한다");
		return scene;
	}

	/** 테스트용 카드 — 프롬프트에 쓰이는 값만 돌려준다 */
	private static ScenarioCard card() {
		ScenarioCard card = mock(ScenarioCard.class);
		when(card.getComplainantRoleName()).thenReturn("손님");
		when(card.getSituation()).thenReturn("영수증 없이 도시락 환불을 요구한다");
		when(card.getComplainantPersona()).thenReturn("바쁜 직장인");
		when(card.getComplainantDemand()).thenReturn("전액 환불");
		when(card.getNonNegotiableLine()).thenReturn("영수증 없는 환불은 불가");
		when(card.getHardTurnLimit()).thenReturn(10);
		return card;
	}

	private String systemPrompt() {
		ScenarioCard card = card();
		SceneFlow flow = SceneFlow.of(card, List.of(scene(1), scene(2)));
		return assembler.systemPrompt(card, Intensity.DEFAULT, flow);
	}

	@Test
	@DisplayName("시스템 프롬프트에 소리 내어 읽히는 말 쓰는 법이 들어간다")
	void includesSpokenStyle() {
		String prompt = systemPrompt();

		assertThat(prompt).contains(ComplainantPromptAssembler.SPOKEN_STYLE.strip());
		assertThat(prompt).contains("[소리 내어 읽히는 말]");
		// 끝 부호로 억양을 정하므로 문장마다 끝 부호를 붙이라고 한다
		assertThat(prompt).contains("문장마다 끝에 마침표·물음표·느낌표·말줄임표");
	}

	@Test
	@DisplayName("구어체 지시는 말투 뒤, 출력 형식 앞에 온다 — 출력 형식이 프롬프트 맨 끝에 남는다")
	void spokenStyleBeforeOutputFormat() {
		String prompt = systemPrompt();

		int tone = prompt.indexOf("[말투]");
		int spoken = prompt.indexOf("[소리 내어 읽히는 말]");
		int output = prompt.indexOf("[출력 형식]");
		assertThat(tone).isLessThan(spoken);
		assertThat(spoken).isLessThan(output);
		// 서식 자리표시자가 남지 않는다
		assertThat(prompt).doesNotContain("%s").doesNotContain("%d");
	}

	@Test
	@DisplayName("1단계는 반말을 금지하고, 2단계부터는 반말을 허용하되 한 대사 안에서 섞지 않게 한다")
	void speechLevelByIntensity() {
		String level1 = ComplainantPromptAssembler.speechLevel(Intensity.LEVEL_1);
		String level2 = ComplainantPromptAssembler.speechLevel(Intensity.LEVEL_2);

		assertThat(level1).contains("존댓말로만").contains("한 문장도 쓰지 않는다");
		assertThat(level2).contains("반말로 바꿔도 된다").contains("섞지 않고");
		assertThat(systemPrompt()).contains(level1);
	}

	@Test
	@DisplayName("되풀이 금지·나이에 맞는 말투·자연스러운 문장 지시가 들어간다")
	void naturalnessRules() {
		String prompt = systemPrompt();

		assertThat(prompt).contains("[되풀이하지 않기]").contains("[너의 나이와 성별에 맞는 말]").contains("[자연스러운 문장]");
		// 잘못 전사된 낱말을 되묻지 않게 한다
		assertThat(prompt).contains("\"명수증\"이 있으면 너는 \"영수증\"으로 알아듣고");
	}
}
