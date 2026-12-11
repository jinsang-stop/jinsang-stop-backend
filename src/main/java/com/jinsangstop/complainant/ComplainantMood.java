package com.jinsangstop.complainant;

import com.jinsangstop.voice.VoiceStyle;

import java.util.Arrays;

/**
 * 민원인 감정 — 화면의 캐릭터 표정과 합성 목소리를 같은 값으로 맞춘다.
 * 화나면 빠르고 높고 크게, 진정하면 느리고 낮고 작게 말한다. 캐릭터의 기본 음높이 위에 더한다.
 */
public enum ComplainantMood {
	ANNOYED("annoyed", 1.06, 0.5, 1.0),
	ANGRY("angry", 1.15, 1.5, 3.0),
	CONFUSED("confused", 0.94, 1.0, 0.0),
	SOFTENING("softening", 0.96, -0.5, -1.0),
	CALM("calm", 0.90, -1.0, -2.0);

	private final String key;
	private final double speed;
	private final double pitchDelta;
	private final double gainDb;

	ComplainantMood(String key, double speed, double pitchDelta, double gainDb) {
		this.key = key;
		this.speed = speed;
		this.pitchDelta = pitchDelta;
		this.gainDb = gainDb;
	}

	/** 화면·이미지 파일 이름에 쓰는 값(annoyed 등) */
	public String key() {
		return key;
	}

	/** 장면의 기본 표정 문자열을 감정으로 바꾼다. 모르는 값이면 짜증 */
	public static ComplainantMood fromKey(String key) {
		return Arrays.stream(values()).filter(m -> m.key.equals(key)).findFirst().orElse(ANNOYED);
	}

	/** 캐릭터 기본 음높이 위에 이 감정을 입힌 목소리 */
	public VoiceStyle voice(double basePitchSemitones) {
		return new VoiceStyle(speed, basePitchSemitones + pitchDelta, gainDb);
	}
}
