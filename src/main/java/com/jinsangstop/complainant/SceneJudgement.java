package com.jinsangstop.complainant;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 장면 판정 — 직원의 이번 말이 지금 장면의 통과 조건을 넘었는가. 연기 호출이 대사와 함께 낸다.
 * 태도 3축 점수가 아니다(채점과 분리, ADR-0009).
 */
public enum SceneJudgement {
	/** 통과 조건을 넘었다 — 다음 장면으로 간다. 마지막 장면이면 진정 종료 */
	PASSED("통과"),
	/** 아직 못 넘었다 — 같은 장면에서 다시 압박한다 */
	NOT_YET("미달"),
	/** 상황과 상관없거나 알아들을 수 없는 말 — 민원인이 되묻는다 */
	OFF_TOPIC("동문서답");

	private final String label;

	SceneJudgement(String label) {
		this.label = label;
	}

	/** 프롬프트·응답 JSON에 쓰는 한국어 값 */
	public String label() {
		return label;
	}

	public static List<String> labels() {
		return Arrays.stream(values()).map(SceneJudgement::label).toList();
	}

	public static Optional<SceneJudgement> fromLabel(String label) {
		return Arrays.stream(values()).filter(j -> j.label.equals(label)).findFirst();
	}
}
