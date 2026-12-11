package com.jinsangstop.card.domain;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 훈련 길이 조절 — 시연처럼 짧게 보여 줘야 할 때 카드 내용은 그대로 두고 장면 수와 턴 상한만 줄인다.
 * 둘 다 0(기본)이면 카드에 적힌 그대로다.
 *
 * <ul>
 *   <li>장면 수(TRAINING_MAX_SCENES): 앞 장면부터 남기되 마지막 장면(진정·마무리)은 항상 남긴다.
 *       예) 3장면 카드에 2 → 1장면 + 마지막 장면.</li>
 *   <li>턴 상한(TRAINING_MAX_TURNS): 카드의 하드 턴 상한보다 작을 때만 그 값으로 줄인다.</li>
 * </ul>
 */
@Component
public class TrainingLength {

	private final int maxScenes;
	private final int maxTurns;

	public TrainingLength(@Value("${jinsangstop.training.max-scenes:0}") int maxScenes,
			@Value("${jinsangstop.training.max-turns:0}") int maxTurns) {
		if (maxScenes < 0 || maxTurns < 0) {
			throw new IllegalStateException("장면 수·턴 상한은 0(제한 없음) 이상이어야 한다");
		}
		this.maxScenes = maxScenes;
		this.maxTurns = maxTurns;
	}

	/** 기본값(카드 그대로) — 테스트용 */
	public static TrainingLength asWritten() {
		return new TrainingLength(0, 0);
	}

	/** 이 카드에 실제로 쓰는 하드 턴 상한 */
	public int turnLimit(ScenarioCard card) {
		int limit = card.getHardTurnLimit();
		return maxTurns > 0 ? Math.min(limit, maxTurns) : limit;
	}

	/** 장면 수를 줄인다. 남긴 장면은 1부터 다시 번호를 매긴다. */
	List<CardScene> shorten(List<CardScene> scenes) {
		if (maxScenes <= 0 || scenes.size() <= maxScenes) {
			return scenes;
		}
		List<CardScene> kept = new ArrayList<>(scenes.subList(0, Math.max(maxScenes - 1, 0)));
		kept.add(scenes.get(scenes.size() - 1));
		List<CardScene> renumbered = new ArrayList<>();
		for (int i = 0; i < kept.size(); i++) {
			renumbered.add(kept.get(i).withOrder(i + 1));
		}
		return renumbered;
	}
}
