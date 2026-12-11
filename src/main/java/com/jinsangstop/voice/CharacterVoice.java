package com.jinsangstop.voice;

/**
 * 캐릭터 기본 목소리 — 카드마다 사람이 정한다. 감정(ComplainantMood)은 이 위에 더한다.
 *
 * @param pitchSemitones 기본 음높이(반음)
 * @param formantShift   음색 비율(낮을수록 굵고 체구 큰 목소리). null이면 음높이를 따라간다
 * @param speed          기본 말 빠르기
 * @param intonation     기본 억양 폭(0~1)
 */
public record CharacterVoice(double pitchSemitones, Double formantShift, double speed, double intonation) {

	/** 조절 없는 기본 목소리 */
	public static final CharacterVoice DEFAULT = new CharacterVoice(0, null, 1.0, 0.5);
}
