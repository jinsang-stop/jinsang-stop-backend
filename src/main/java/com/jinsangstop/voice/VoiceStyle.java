package com.jinsangstop.voice;

/**
 * 합성 목소리 — 말 빠르기·음높이(반음)·음량(dB)·음색(포먼트 비율)·억양 폭.
 * MeloTTS 한국어 모델은 화자가 하나뿐이라, 음성 서비스가 억양 폭은 합성 중에, 나머지는 합성 뒤에 입혀
 * 캐릭터와 감정을 나눈다.
 *
 * @param formantShift 원래 목소리 기준 음색 비율(0.75~1.25). null이면 보내지 않는다(포먼트가 음높이를 따라감)
 * @param intonation   억양 폭(0~1). 0.5가 합성기 기본값이다
 */
public record VoiceStyle(double speed, double pitchSemitones, double gainDb, Double formantShift, double intonation) {

	/** 조절 없음 */
	public static final VoiceStyle NEUTRAL = new VoiceStyle(1.0, 0.0, 0.0);

	/** 음색·억양을 건드리지 않는 목소리 */
	public VoiceStyle(double speed, double pitchSemitones, double gainDb) {
		this(speed, pitchSemitones, gainDb, null, 0.5);
	}

	/** 음성 서비스가 받는 범위를 넘지 않게 자른다 */
	public VoiceStyle {
		pitchSemitones = clamp(pitchSemitones, -12, 12);
		gainDb = clamp(gainDb, -12, 12);
		speed = clamp(speed, 0.5, 2.0);
		formantShift = formantShift == null ? null : clamp(formantShift, 0.75, 1.25);
		intonation = clamp(intonation, 0, 1);
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}
}
