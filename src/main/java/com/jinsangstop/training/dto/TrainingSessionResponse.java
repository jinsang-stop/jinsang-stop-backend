package com.jinsangstop.training.dto;

import com.jinsangstop.card.domain.ScenarioCard;
import com.jinsangstop.card.domain.SceneFlow;
import com.jinsangstop.training.domain.TrainingSession;
import com.jinsangstop.training.domain.TrainingSessionStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 훈련 세션 정보. 카드의 진정 조건·양보 불가선·장면 통과 조건은 담지 않는다.
 */
@Schema(description = "훈련 세션 정보")
public record TrainingSessionResponse(
		@Schema(description = "세션 식별자 — 발화 턴 제출 주소에 쓴다", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
		Long sessionId,
		@Schema(description = "고른 카드 식별자", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
		Long cardId,
		@Schema(description = "민원인 화면 표시 역할명 — 대화 화면의 상대 이름표", example = "손님",
				requiredMode = Schema.RequiredMode.REQUIRED)
		String complainantRoleName,
		@Schema(description = "강도(1~3)", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
		int intensity,
		@Schema(description = "하드 턴 상한 — 진행 표시(예: 3/12)에 쓴다", example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
		int hardTurnLimit,
		@Schema(description = "세션 상태 — 진행 중이 아니면 종료 사유다. IN_PROGRESS / CALMED(진정 종료) / TURN_LIMIT_REACHED(진정시키지 못한 채 종료) / ABORTED(사용자 중단) / SYSTEM_ERROR(시스템 오류로 중단) / ABANDONED(방치되어 정리됨)",
				example = "IN_PROGRESS", requiredMode = Schema.RequiredMode.REQUIRED)
		TrainingSessionStatus status,
		@Schema(description = "확정된 발화 턴 수(시작 직후 0)", example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
		int turnCount,
		@Schema(description = "시작 시각", example = "2026-10-28T14:00:00", requiredMode = Schema.RequiredMode.REQUIRED)
		LocalDateTime startedAt,
		@Schema(description = "소요 턴 수 — 진정 종료(CALMED)일 때만 값이 있다")
		Integer turnsToCalm,
		@Schema(description = "종료 시각 — 진행 중이면 null")
		LocalDateTime endedAt,
		@Schema(description = "카드의 장면 순서 — 화면 진행 막대에 쓴다", requiredMode = Schema.RequiredMode.REQUIRED)
		List<SceneSummary> scenes,
		@Schema(description = "지금 장면(1부터)", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
		int currentScene,
		@Schema(description = "민원인의 첫 마디 — 세션 시작 응답에만 온다. 카드에 없으면 null",
				example = "저기요! 어제 여기서 산 도시락인데 열어 보니까 상했잖아요.")
		String openingLine,
		@Schema(description = "첫 마디 합성 음성(Base64 WAV) — 세션 시작 응답에만 온다. 합성에 실패하면 null")
		String openingAudio,
		@Schema(description = "첫 마디 음성 형식", example = "audio/wav")
		String openingAudioContentType
) {

	/** 장면 하나 — 이름과 기본 표정만. 통과 조건은 내려가지 않는다 */
	@Schema(description = "장면")
	public record SceneSummary(
			@Schema(description = "순서(1부터)", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
			int order,
			@Schema(description = "장면 이름", example = "불만 터뜨리기", requiredMode = Schema.RequiredMode.REQUIRED)
			String title,
			@Schema(description = "이 장면에서 민원인의 기본 표정 — annoyed / angry", example = "annoyed",
					requiredMode = Schema.RequiredMode.REQUIRED)
			String mood
	) {
	}

	/** 세션·카드·장면에서 만든다(첫 마디 없음 — 조회·중단 응답). */
	public static TrainingSessionResponse of(TrainingSession session, ScenarioCard card, SceneFlow flow) {
		return of(session, card, flow, null, null);
	}

	/** 세션 시작 응답 — 첫 마디와 그 합성 음성을 싣는다. */
	public static TrainingSessionResponse of(TrainingSession session, ScenarioCard card, SceneFlow flow,
			String openingLine, String openingAudio) {
		List<SceneSummary> scenes = flow.scenes().stream()
				.map(s -> new SceneSummary(s.getSceneOrder(), s.getTitle(), s.getMood()))
				.toList();
		return new TrainingSessionResponse(
				session.getId(),
				card.getId(),
				card.getComplainantRoleName(),
				session.getIntensity(),
				card.getHardTurnLimit(),
				session.getStatus(),
				session.getTurnCount(),
				session.getStartedAt(),
				session.getTurnsToCalm(),
				session.getEndedAt(),
				scenes,
				session.getCurrentScene(),
				openingLine,
				openingAudio,
				openingAudio == null ? null : "audio/wav");
	}
}
