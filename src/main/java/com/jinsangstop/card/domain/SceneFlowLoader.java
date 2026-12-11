package com.jinsangstop.card.domain;

import org.springframework.stereotype.Component;

/** 카드의 장면 순서를 읽는다. */
@Component
public class SceneFlowLoader {

	private final CardSceneRepository cardSceneRepository;

	public SceneFlowLoader(CardSceneRepository cardSceneRepository) {
		this.cardSceneRepository = cardSceneRepository;
	}

	public SceneFlow load(ScenarioCard card) {
		return SceneFlow.of(card, cardSceneRepository.findAllByCardIdOrderBySceneOrderAsc(card.getId()));
	}
}
