package com.jinsangstop.complainant;

import com.jinsangstop.voice.CharacterVoice;
import com.jinsangstop.voice.VoiceStyle;

import java.util.Arrays;

/**
 * 민원인 감정 — 화면의 캐릭터 표정과 합성 목소리를 같은 값으로 맞춘다.
 * 화나면 빠르고 높고 크고 억양이 출렁이게, 진정하면 느리고 낮고 작고 평탄하게 말한다.
 * 캐릭터 기본 목소리(CharacterVoice) 위에 더한다 — 빠르기는 곱하고 음높이·음량·억양 폭은 더한다.
 * 감정끼리 확실히 구분되게 차이를 크게 잡았다(분노와 진정의 음높이 차 3반음, 음량 차 7dB).
 */
public enum ComplainantMood {
	ANNOYED("annoyed", 1.06, 0.5, 1.0, 0.10),
	ANGRY("angry", 1.15, 2.0, 4.0, 0.30),
	CONFUSED("confused", 0.95, 1.5, 0.0, 0.15),
	SOFTENING("softening", 0.96, -0.5, -1.0, -0.10),
	CALM("calm", 0.90, -1.0, -3.0, -0.20);

	private final String key;
	private final double speed;
	private final double pitchDelta;
	private final double gainDb;
	private final double intonationDelta;

	ComplainantMood(String key, double speed, double pitchDelta, double gainDb, double intonationDelta) {
		this.key = key;
		this.speed = speed;
		this.pitchDelta = pitchDelta;
		this.gainDb = gainDb;
		this.intonationDelta = intonationDelta;
	}

	/** 화면·이미지 파일 이름에 쓰는 값(annoyed 등) */
	public String key() {
		return key;
	}

	/** 장면의 기본 표정 문자열을 감정으로 바꾼다. 모르는 값이면 짜증 */
	public static ComplainantMood fromKey(String key) {
		return Arrays.stream(values()).filter(m -> m.key.equals(key)).findFirst().orElse(ANNOYED);
	}

	/** 캐릭터 기본 목소리 위에 이 감정을 입힌 목소리 */
	public VoiceStyle voice(CharacterVoice character) {
		return new VoiceStyle(character.speed() * speed, character.pitchSemitones() + pitchDelta, gainDb,
				character.formantShift(), character.intonation() + intonationDelta);
	}
}
