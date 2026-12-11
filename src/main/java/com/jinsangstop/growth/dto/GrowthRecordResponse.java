package com.jinsangstop.growth.dto;

import com.jinsangstop.growth.GrowthEligibility;
import com.jinsangstop.training.domain.TrainingSession;
import com.jinsangstop.training.domain.TrainingSessionStatus;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 성장 기록 — 같은 사용자·카드·강도로 끝까지 한 훈련들의 턴 수 시계열(ADR-0004).
 * 진정시키지 못한 훈련(턴 상한 도달)도 "실패" 점으로 남는다.
 * 강도가 다른 세션은 섞지 않는다. 합산 점수는 없다.
 */
@Schema(description = "성장 기록 — 한 카드·한 강도의 시계열")
public record GrowthRecordResponse(
		@Schema(description = "카드 식별자", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
		Long cardId,
		@Schema(description = "카드 이름", example = "영수증 없는 도시락 환불", requiredMode = Schema.RequiredMode.REQUIRED)
		String cardName,
		@Schema(description = "강도 — 이 시계열의 모든 점은 같은 강도다", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
		int intensity,
		@Schema(description = "경계 설정 하한선이 정해졌는지. true면 경계 설정 평균이 하한선 아래인 세션은 점이 되지 않는다",
				example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
		boolean boundaryThresholdConfigured,
		@ArraySchema(arraySchema = @Schema(description = "그래프의 점 — 종료 시각 오름차순. 주지표는 turns"))
		List<Point> points
) {

	/** 그래프의 점 하나 = 편입된 세션 하나 */
	@Schema(description = "성장 기록의 점")
	public record Point(
			@Schema(description = "세션 식별자 — 점을 누르면 리포트로", example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
			Long sessionId,
			@Schema(description = "세션 종료 시각(x축)", example = "2026-10-28T15:00:00", requiredMode = Schema.RequiredMode.REQUIRED)
			LocalDateTime endedAt,
			@Schema(description = "진정시켰는지 — false면 턴 상한에 닿아 실패한 훈련", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
			boolean calmed,
			@Schema(description = "턴 수(주지표, y축) — 진정했으면 소요 턴 수, 실패면 쓴 턴 수(=턴 상한). 작을수록 빨리 진정시켰다",
					example = "4", requiredMode = Schema.RequiredMode.REQUIRED)
			int turns,
			@Schema(description = "소요 턴 수 — 진정 종료일 때만, 실패면 null", example = "4", nullable = true)
			Integer turnsToCalm,
			@Schema(description = "정서 안정 평균(보조 지표) — 채점된 턴이 없으면 null", example = "4.25", nullable = true)
			Double emotionalStability,
			@Schema(description = "공감 인정 평균(보조 지표) — 채점된 턴이 없으면 null", example = "3.5", nullable = true)
			Double empathyAcknowledgement,
			@Schema(description = "경계 설정 평균(보조 지표) — 채점된 턴이 없으면 null", example = "4.0", nullable = true)
			Double boundarySetting
	) {
		public static Point of(TrainingSession session, GrowthEligibility.AxisAverages averages) {
			boolean calmed = session.getStatus() == TrainingSessionStatus.CALMED;
			return new Point(session.getId(), session.getEndedAt(), calmed,
					calmed ? session.getTurnsToCalm() : session.getTurnCount(), session.getTurnsToCalm(),
					averages.emotionalStability(), averages.empathyAcknowledgement(), averages.boundarySetting());
		}
	}
}
