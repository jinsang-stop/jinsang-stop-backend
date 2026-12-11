package com.jinsangstop.voice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HttpVoiceClientBodyTest {

	@Test
	@DisplayName("합성 요청에 음색·억양을 싣고, 음색이 없으면 빼고 보낸다")
	void synthesisBody() {
		assertThat(HttpVoiceClient.synthesisBody("네?", new VoiceStyle(1.1, -5, 3, 0.84, 0.8)))
				.containsEntry("formant_shift", 0.84)
				.containsEntry("intonation", 0.8)
				.containsEntry("pitch_semitones", -5.0);
		assertThat(HttpVoiceClient.synthesisBody("네?", VoiceStyle.NEUTRAL))
				.doesNotContainKey("formant_shift")
				.containsEntry("intonation", 0.5);
	}
}
