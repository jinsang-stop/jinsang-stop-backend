package com.jinsangstop.complainant;

import static org.assertj.core.api.Assertions.assertThat;

import com.jinsangstop.voice.CharacterVoice;
import com.jinsangstop.voice.VoiceStyle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ComplainantMoodTest {

	private static final CharacterVoice MAN = new CharacterVoice(-5.5, 0.84, 1.0, 0.55);
	private static final CharacterVoice WOMAN = new CharacterVoice(1.0, 1.07, 1.08, 0.65);

	@Test
	@DisplayName("같은 감정이라도 캐릭터마다 음높이·음색·빠르기가 다르다")
	void charactersSoundDifferent() {
		VoiceStyle man = ComplainantMood.ANGRY.voice(MAN);
		VoiceStyle woman = ComplainantMood.ANGRY.voice(WOMAN);
		assertThat(woman.pitchSemitones() - man.pitchSemitones()).isGreaterThanOrEqualTo(6);
		assertThat(woman.formantShift()).isGreaterThan(man.formantShift());
		assertThat(woman.speed()).isGreaterThan(man.speed());
	}

	@Test
	@DisplayName("분노와 진정은 음높이·음량·억양 폭이 확실히 차이 난다")
	void angerAndCalmAreFarApart() {
		VoiceStyle angry = ComplainantMood.ANGRY.voice(MAN);
		VoiceStyle calm = ComplainantMood.CALM.voice(MAN);
		assertThat(angry.pitchSemitones() - calm.pitchSemitones()).isGreaterThanOrEqualTo(3);
		assertThat(angry.gainDb() - calm.gainDb()).isGreaterThanOrEqualTo(6);
		assertThat(angry.intonation() - calm.intonation()).isGreaterThanOrEqualTo(0.4);
	}

	@Test
	@DisplayName("범위를 벗어난 값은 음성 서비스가 받는 범위로 잘린다")
	void clampsToVoiceServiceRange() {
		VoiceStyle style = ComplainantMood.ANGRY.voice(new CharacterVoice(11, 1.5, 1.0, 0.95));
		assertThat(style.pitchSemitones()).isEqualTo(12);
		assertThat(style.formantShift()).isEqualTo(1.25);
		assertThat(style.intonation()).isEqualTo(1.0);
	}
}
