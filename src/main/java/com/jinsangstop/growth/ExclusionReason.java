package com.jinsangstop.growth;

/**
 * 성장 기록 미편입 사유(슬라이스 #8 계약). 여러 개가 함께 붙을 수 있다.
 * 사용자가 "왜 내 기록에 안 남았는지" 알 수 있도록 리포트에 반드시 표시한다(ADR-0004).
 */
public enum ExclusionReason {

	/** 끝까지 하지 않음 — 중단·시스템 오류·방치. 진정시키지 못하고 턴 상한에 닿은 훈련은 "실패"로 기록에 남는다 */
	NOT_COMPLETED("중단했거나 오류로 끝난 훈련은 성장 기록에 들어가지 않아요."),
	/** 발화 턴이 하나도 없음 */
	NO_TURNS("말한 턴이 없어 성장 기록에 넣지 않았어요."),
	/** 경계 설정이 하한선 미만 — 요구를 들어줘 빨리 끝내는 경로를 막는 장치. 하한선을 설정했을 때만 적용한다 */
	BOUNDARY_BELOW_THRESHOLD("경계 설정 점수가 기준에 못 미쳐 성장 기록에 넣지 않았어요. 요구를 들어줘서 빨리 끝내는 것은 성장으로 보지 않아요.");

	/** 사용자 표시용 문구 */
	private final String message;

	ExclusionReason(String message) {
		this.message = message;
	}

	public String message() {
		return message;
	}
}
