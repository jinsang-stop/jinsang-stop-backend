package com.jinsangstop.card.domain;

import org.springframework.stereotype.Component;

/** 카드의 장면 순서를 읽는다. */
@Component
public class SceneFlowLoader {

	private final CardSceneRepository cardSceneRepository;
	private final TrainingLength trainingLength;

	public SceneFlowLoader(CardSceneRepository cardSceneRepository, TrainingLength trainingLength) {
		this.cardSceneRepository = cardSceneRepository;
		this.trainingLength = trainingLength;
	}

	public SceneFlow load(ScenarioCard card) {
		return SceneFlow.of(card,
				trainingLength.shorten(cardSceneRepository.findAllByCardIdOrderBySceneOrderAsc(card.getId())),
				trainingLength.turnLimit(card));
	}
}
