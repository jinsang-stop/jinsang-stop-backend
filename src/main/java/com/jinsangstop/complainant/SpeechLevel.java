package com.jinsangstop.complainant;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * 말씨 검사 — 대사가 존댓말로만 끝나는지 문장 끝 글자로 가려낸다.
 * 1단계(존댓말 유지)에서 "그러네?", "해 줬는데."처럼 반말 어미가 새는 일이 있어(backend#24, 2026-12-17 실측)
 * 연기 결과를 한 번 다시 뽑을지 정하는 데 쓴다. 금칙 표현 같은 안전 검사(출력 검사)가 아니라 연기 품질 검사다.
 */
public final class SpeechLevel {

	/** 문장 끝 부호로 문장을 나눈다 */
	private static final Pattern SENTENCE_END = Pattern.compile("[.?!…]+");
	/** 존댓말 문장이 끝나는 글자 — -요, -습니다/-ㅂ니다, -습니까, -죠, -세요 */
	private static final Set<Character> POLITE_LAST = Set.of('요', '다', '까', '죠');
	/** 이 글자 수 이하의 짧은 조각("하", "거참", "아니")은 말머리 감탄으로 보고 검사하지 않는다 */
	private static final int INTERJECTION_MAX_CHARS = 2;

	private SpeechLevel() {
	}

	/** 모든 문장이 존댓말 어미로 끝나면 true. 한글이 없는 조각과 짧은 감탄은 건너뛴다 */
	public static boolean isPolite(String line) {
		for (String sentence : SENTENCE_END.split(line)) {
			String hangul = sentence.replaceAll("[^가-힣]", "");
			if (hangul.length() <= INTERJECTION_MAX_CHARS) {
				continue;
			}
			// 쉼표 뒤 마지막 덩어리가 아니라 문장 전체의 마지막 한글 글자를 본다
			char last = hangul.charAt(hangul.length() - 1);
			if (!POLITE_LAST.contains(last)) {
				return false;
			}
		}
		return true;
	}
}
