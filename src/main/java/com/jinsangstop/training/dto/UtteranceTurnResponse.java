package com.jinsangstop.training.dto;

import com.jinsangstop.complainant.SceneJudgement;
import com.jinsangstop.training.domain.TrainingSessionStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 발화 턴 응답 — 사용자 전사 + 민원인 응답(장면 판정·대사·합성 음성) + 태도 3축 점수.
 * 목소리가 들리지 않았으면(빈 전사) kind=UNHEARD로, 턴을 소모하지 않고 민원인이 "안 들린다"고 되묻는 대사만 온다.
 */
@Schema(description = "발화 턴 응답")
public record UtteranceTurnResponse(
		@Schema(description = "TURN(확정된 턴) / UNHEARD(목소리가 안 들림 — 턴 미소모, 다시 말하면 된다)",
				example = "TURN", requiredMode = Schema.RequiredMode.REQUIRED)
		Kind kind,
		@Schema(description = "세션 식별자", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
		Long sessionId,
		@Schema(description = "턴 번호(1부터). UNHEARD면 지금까지 확정된 턴 수 그대로다", example = "1",
				requiredMode = Schema.RequiredMode.REQUIRED)
		int turnNumber,
		@Schema(description = "사용자 발화 전사 — UNHEARD면 빈 문자열", example = "죄송합니다 손님",
				requiredMode = Schema.RequiredMode.REQUIRED)
		String userTranscript,
		@Schema(description = "민원인 대사 — 화면에 역할명(complainantRoleName)과 함께 표시. 출력 검사를 통과한 것만 온다",
				example = "죄송하면 다예요? 지금 바로 환불해 달라고요.", requiredMode = Schema.RequiredMode.REQUIRED)
		String complainantLine,
		@Schema(description = "민원인이 이 턴에서 진정했는지(마지막 장면 통과)", example = "false",
				requiredMode = Schema.RequiredMode.REQUIRED)
		boolean calmed,
		@Schema(description = "장면 판정 — PASSED(통과, 다음 장면으로) / NOT_YET(미달) / OFF_TOPIC(동문서답). UNHEARD면 null")
		SceneJudgement judgement,
		@Schema(description = "판정 근거 — 사용자에게 보여 주는 피드백 한 줄. UNHEARD면 null",
				example = "불편을 먼저 인정해서 손님이 한발 물러섰어요.")
		String judgementReason,
		@Schema(description = "이 턴 처리 후 지금 장면(1부터)", example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
		int sceneOrder,
		@Schema(description = "이 턴으로 다음 장면으로 넘어갔는지", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
		boolean sceneAdvanced,
		@Schema(description = "이 대사의 민원인 감정 — annoyed / angry / confused / softening / calm. 화면 표정과 합성 목소리가 같은 값을 쓴다",
				example = "angry", requiredMode = Schema.RequiredMode.REQUIRED)
		String complainantMood,
		@Schema(description = "민원인 대사 합성 음성(Base64). 디코딩해 바로 재생한다 — 서버에 보관하지 않으므로 다시 받을 수 없다",
				example = "UklGRiQAAABXQVZFZm10IBAAAAABAAEARKwAAIhYAQACABAAZGF0YQAAAAA=",
				requiredMode = Schema.RequiredMode.REQUIRED)
		String complainantAudio,
		@Schema(description = "합성 음성 형식", example = "audio/wav", requiredMode = Schema.RequiredMode.REQUIRED)
		String complainantAudioContentType,
		@Schema(description = "이 턴의 태도 3축 점수. 채점이 늦으면 status=PENDING으로 오고, 점수 조회 API로 다시 받는다. UNHEARD면 null")
		TurnScoreResponse score,
		@Schema(description = "이 턴 처리 후 세션 상태 — IN_PROGRESS면 계속, CALMED·TURN_LIMIT_REACHED면 세션이 끝났으니 종료 화면으로",
				example = "IN_PROGRESS", requiredMode = Schema.RequiredMode.REQUIRED)
		TrainingSessionStatus sessionStatus,
		@Schema(description = "소요 턴 수 — 이 턴으로 진정 종료됐을 때만 값이 있다")
		Integer turnsToCalm
) {

	/** 응답 종류 */
	public enum Kind {
		/** 확정된 발화 턴 */
		TURN,
		/** 목소리가 들리지 않았다 — 턴을 소모하지 않는다 */
		UNHEARD
	}
}
