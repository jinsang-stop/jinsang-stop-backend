package com.jinsangstop.card.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TrainingLengthTest {

	private static CardScene scene(int order, String title) {
		CardScene scene = new CardScene();
		ReflectionTestUtils.setField(scene, "sceneOrder", order);
		ReflectionTestUtils.setField(scene, "title", title);
		ReflectionTestUtils.setField(scene, "mood", "angry");
		return scene;
	}

	private static ScenarioCard card(int hardTurnLimit) {
		ScenarioCard card = org.mockito.Mockito.mock(ScenarioCard.class);
		org.mockito.Mockito.when(card.getHardTurnLimit()).thenReturn(hardTurnLimit);
		return card;
	}

	private final List<CardScene> three = List.of(scene(1, "불만"), scene(2, "고집"), scene(3, "마무리"));

	@Test
	@DisplayName("0이면 카드에 적힌 그대로다")
	void asWritten() {
		TrainingLength length = TrainingLength.asWritten();
		assertThat(length.shorten(three)).isSameAs(three);
		assertThat(length.turnLimit(card(12))).isEqualTo(12);
	}

	@Test
	@DisplayName("장면을 줄이면 앞 장면과 마지막 장면을 남기고 1부터 다시 번호를 매긴다")
	void shortenKeepsLastScene() {
		List<CardScene> two = new TrainingLength(2, 0).shorten(three);
		assertThat(two).extracting(CardScene::getTitle).containsExactly("불만", "마무리");
		assertThat(two).extracting(CardScene::getSceneOrder).containsExactly(1, 2);
		// 원본(영속 엔티티)은 건드리지 않는다
		assertThat(three.get(2).getSceneOrder()).isEqualTo(3);

		assertThat(new TrainingLength(1, 0).shorten(three)).extracting(CardScene::getTitle).containsExactly("마무리");
		assertThat(new TrainingLength(5, 0).shorten(three)).isSameAs(three);
	}

	@Test
	@DisplayName("턴 상한은 카드 값보다 작을 때만 줄인다")
	void turnLimit() {
		assertThat(new TrainingLength(0, 6).turnLimit(card(12))).isEqualTo(6);
		assertThat(new TrainingLength(0, 20).turnLimit(card(12))).isEqualTo(12);
	}
}
