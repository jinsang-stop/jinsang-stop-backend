package com.jinsangstop.voice;

/**
 * 합성 목소리 — 말 빠르기·음높이(반음)·음량(dB).
 * MeloTTS 한국어 모델은 화자가 하나뿐이고 감정 조절값이 없어서, 음성 서비스가 합성 뒤에 음높이·음량을 입힌다.
 */
public record VoiceStyle(double speed, double pitchSemitones, double gainDb) {

	/** 조절 없음 */
	public static final VoiceStyle NEUTRAL = new VoiceStyle(1.0, 0.0, 0.0);

	/** 음성 서비스가 받는 범위(±12)를 넘지 않게 자른다 */
	public VoiceStyle {
		pitchSemitones = Math.max(-12, Math.min(12, pitchSemitones));
		gainDb = Math.max(-12, Math.min(12, gainDb));
		speed = Math.max(0.5, Math.min(2.0, speed));
	}
}
