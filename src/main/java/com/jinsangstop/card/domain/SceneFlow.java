package com.jinsangstop.card.domain;

import java.util.List;

/**
 * 카드 하나의 장면 순서와 실제로 쓰는 하드 턴 상한. 장면을 쓰지 않은 카드는 진정 조건 하나짜리 장면으로 본다.
 * 둘 다 훈련 길이 설정(TrainingLength)이 줄였을 수 있다 — 카드에 적힌 값 대신 이 값을 쓴다.
 */
public record SceneFlow(List<CardScene> scenes, int hardTurnLimit) {

	public SceneFlow {
		if (scenes.isEmpty()) {
			throw new IllegalArgumentException("장면이 하나 이상 있어야 한다");
		}
		scenes = List.copyOf(scenes);
	}

	public static SceneFlow of(ScenarioCard card, List<CardScene> scenes) {
		return of(card, scenes, card.getHardTurnLimit());
	}

	public static SceneFlow of(ScenarioCard card, List<CardScene> scenes, int hardTurnLimit) {
		return new SceneFlow(scenes.isEmpty() ? List.of(CardScene.single(card)) : scenes, hardTurnLimit);
	}

	public int size() {
		return scenes.size();
	}

	/** 순서(1부터)로 장면을 찾는다. 범위를 벗어나면 마지막 장면 */
	public CardScene at(int order) {
		return scenes.get(Math.min(Math.max(order, 1), scenes.size()) - 1);
	}

	public boolean isLast(int order) {
		return order >= scenes.size();
	}
}
