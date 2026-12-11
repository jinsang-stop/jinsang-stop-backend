package com.jinsangstop.card.domain;

import java.util.List;

/**
 * 카드 하나의 장면 순서. 장면을 쓰지 않은 카드는 진정 조건 하나짜리 장면으로 본다.
 */
public record SceneFlow(List<CardScene> scenes) {

	public SceneFlow {
		if (scenes.isEmpty()) {
			throw new IllegalArgumentException("장면이 하나 이상 있어야 한다");
		}
		scenes = List.copyOf(scenes);
	}

	public static SceneFlow of(ScenarioCard card, List<CardScene> scenes) {
		return new SceneFlow(scenes.isEmpty() ? List.of(CardScene.single(card)) : scenes);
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
