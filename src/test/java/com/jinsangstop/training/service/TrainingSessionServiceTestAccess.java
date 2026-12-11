package com.jinsangstop.training.service;

import java.util.List;

/** 테스트에서 서비스 패키지 내부 상수를 읽기 위한 통로 */
public final class TrainingSessionServiceTestAccess {

	private TrainingSessionServiceTestAccess() {
	}

	public static List<String> unheardLines() {
		return TrainingSessionService.UNHEARD_LINES;
	}
}
