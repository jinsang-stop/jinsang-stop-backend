package com.jinsangstop.card.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 장면 — 시나리오 카드 안의 한 국면. 직원 응대가 통과 조건을 넘으면 다음 장면으로 간다.
 * 카드처럼 사람이 쓴다(ADR-0003). 통과 조건은 연기 프롬프트에만 쓰고 프론트에는 내려가지 않는다.
 */
@Entity
@Table(name = "card_scene")
public class CardScene {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "card_id", nullable = false)
	private Long cardId;

	/** 장면 순서(1부터) */
	@Column(name = "scene_order", nullable = false)
	private int sceneOrder;

	/** 장면 이름 — 화면 진행 막대에 보인다 */
	@Column(nullable = false, length = 40)
	private String title;

	/** 이 장면에서 민원인이 하는 행동 */
	@Column(name = "complainant_behavior", nullable = false, columnDefinition = "TEXT")
	private String complainantBehavior;

	/** 직원이 넘어야 하는 기준 — 프론트에 내려가지 않는다 */
	@Column(name = "pass_condition", nullable = false, columnDefinition = "TEXT")
	private String passCondition;

	/** 이 장면에서 민원인의 기본 표정 */
	@Column(nullable = false, length = 20)
	private String mood;

	protected CardScene() {
	}

	/** 카드에 장면이 없을 때 쓰는 기본 장면(진정 조건 하나) — 테스트·장면 미작성 카드용 */
	static CardScene single(ScenarioCard card) {
		CardScene scene = new CardScene();
		scene.cardId = card.getId();
		scene.sceneOrder = 1;
		scene.title = "진정시키기";
		scene.complainantBehavior = card.getComplainantPersona();
		scene.passCondition = card.getCalmingCondition();
		scene.mood = "angry";
		return scene;
	}

	/** 순서만 바꾼 사본 — 훈련 길이를 줄일 때 쓴다. 저장하지 않는다(영속 상태가 아니다) */
	CardScene withOrder(int order) {
		CardScene copy = new CardScene();
		copy.cardId = cardId;
		copy.sceneOrder = order;
		copy.title = title;
		copy.complainantBehavior = complainantBehavior;
		copy.passCondition = passCondition;
		copy.mood = mood;
		return copy;
	}

	public Long getCardId() {
		return cardId;
	}

	public int getSceneOrder() {
		return sceneOrder;
	}

	public String getTitle() {
		return title;
	}

	public String getComplainantBehavior() {
		return complainantBehavior;
	}

	public String getPassCondition() {
		return passCondition;
	}

	public String getMood() {
		return mood;
	}
}
