package com.jinsangstop.support;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 테스트 사이 데이터 정리. 테스트 클래스들이 같은 인메모리 H2를 공유하므로 외래 키 순서대로 비운다.
 * 시드 데이터(공식 카드)는 건드리지 않는다.
 */
public final class TestDataCleaner {

	private TestDataCleaner() {
	}

	/**
	 * 발화 턴 → 훈련 세션 → 사용자 순으로 지운다.
	 * 카드의 장면과 첫 마디도 비운다 — 기존 테스트는 "진정 조건 하나짜리 장면"(통과 = 진정)과
	 * "첫 마디 합성 없음"을 전제로 쓰였다. 장면 흐름은 {@link #seedScenes}로 따로 넣어 시험한다.
	 */
	public static void clearUserData(JdbcTemplate jdbcTemplate) {
		jdbcTemplate.update("DELETE FROM utterance_turn");
		jdbcTemplate.update("DELETE FROM training_session");
		jdbcTemplate.update("DELETE FROM user_account");
		jdbcTemplate.update("DELETE FROM card_scene");
		jdbcTemplate.update("UPDATE scenario_card SET opening_line = NULL");
	}

	/** 카드에 장면 세 개와 첫 마디를 넣는다(장면 흐름 테스트용). */
	public static void seedScenes(JdbcTemplate jdbcTemplate, long cardId, String openingLine) {
		jdbcTemplate.update("UPDATE scenario_card SET opening_line = ? WHERE id = ?", openingLine, cardId);
		String[][] scenes = {
				{"불만 터뜨리기", "불쾌감을 쏟아낸다.", "불편을 먼저 인정한다.", "annoyed"},
				{"현금 환불 고집", "현금 환불을 재촉한다.", "안 되는 것을 차분히 설명한다.", "angry"},
				{"대안 받아들이기", "확인 절차를 귀찮아한다.", "확인 가능한 대안을 제시한다.", "annoyed"}};
		for (int i = 0; i < scenes.length; i++) {
			jdbcTemplate.update("INSERT INTO card_scene (card_id, scene_order, title, complainant_behavior, "
					+ "pass_condition, mood) VALUES (?, ?, ?, ?, ?, ?)",
					cardId, i + 1, scenes[i][0], scenes[i][1], scenes[i][2], scenes[i][3]);
		}
	}
}
