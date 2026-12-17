package com.jinsangstop.complainant;

import com.jinsangstop.card.domain.ScenarioCard;
import com.jinsangstop.card.domain.SceneFlow;
import com.jinsangstop.complainant.ComplainantPromptAssembler.PastTurn;
import com.jinsangstop.complainant.safety.OutputChecker;
import com.jinsangstop.inference.InferenceClient;
import com.jinsangstop.inference.InferenceClient.ChatRequest;
import com.jinsangstop.inference.InferenceClient.Message;
import com.jinsangstop.intensity.domain.Intensity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * 민원인 연기 — 프롬프트를 조립해 추론 서비스(슬롯 0)를 부르고, 출력 검사를 통과한 대사만 돌려준다.
 * 점수를 매기지 않는다(채점 모듈과 컨텍스트 분리, ADR-0009).
 */
@Component
public class ComplainantActor {

	private static final Logger log = LoggerFactory.getLogger(ComplainantActor.class);

	/** 연기 전용 슬롯 — 채점(1번)과 섞이지 않게 고정한다. 서버가 범위를 검사하지 않으므로 여기서 맞춘다 */
	public static final int ACTING_SLOT = 0;
	/** 1단계 말씨를 어겼을 때 다시 생성하며 덧붙이는 고침 요청 */
	static final String SPEECH_LEVEL_CORRECTION = "[말씨 고침] 방금 네 \"대사\"에 반말 어미가 있었다. 지금은 1단계라 존댓말만 쓴다. "
			+ "판정과 뜻은 그대로 두고, \"대사\"의 모든 문장을 \"-요\", \"-죠\", \"-습니다\"로 끝내 같은 형식으로 다시 답한다.";
	/** 출력 검사에 실패하면 이 횟수만큼 다시 생성한다(처음 1회 + 재시도 1회) */
	private static final int MAX_ATTEMPTS = 2;

	private final InferenceClient inferenceClient;
	private final ComplainantPromptAssembler promptAssembler;
	private final OutputChecker outputChecker;
	private final JsonMapper jsonMapper;
	private final double temperature;
	private final int maxTokens;
	/** temperature 외 샘플링 값(top_p 등) */
	private final InferenceClient.Sampling sampling;

	public ComplainantActor(InferenceClient inferenceClient, ComplainantPromptAssembler promptAssembler,
			OutputChecker outputChecker, JsonMapper jsonMapper,
			@Value("${jinsangstop.acting.temperature}") double temperature,
			@Value("${jinsangstop.acting.max-tokens}") int maxTokens,
			@Value("${jinsangstop.acting.top-p:0.8}") double topP,
			@Value("${jinsangstop.acting.top-k:20}") int topK,
			@Value("${jinsangstop.acting.min-p:0.0}") double minP,
			@Value("${jinsangstop.acting.presence-penalty:0.5}") double presencePenalty) {
		this.inferenceClient = inferenceClient;
		this.promptAssembler = promptAssembler;
		this.outputChecker = outputChecker;
		this.jsonMapper = jsonMapper;
		this.temperature = temperature;
		this.maxTokens = maxTokens;
		this.sampling = new InferenceClient.Sampling(topP, topK, minP, presencePenalty);
	}

	/** 검사를 통과한 민원인 응답 — 장면 판정, 사용자에게 보여 줄 판정 근거, 대사 */
	public record ComplainantReply(SceneJudgement judgement, String judgementReason, String line, int attempts) {
	}

	/**
	 * 민원인 대사를 만든다.
	 *
	 * @param currentScene 이번 턴의 장면 순서(1부터)
	 * @param sessionSeed  세션마다 기록한 시드. 재시도는 시드를 바꿔 다른 대사를 얻는다
	 * @throws OutputRejectedException 재시도까지 출력 검사를 통과하지 못함 → 세션을 시스템 오류로 끝낸다
	 * @throws com.jinsangstop.inference.InferenceServiceException 추론 서비스 장애
	 */
	public ComplainantReply reply(ScenarioCard card, Intensity intensity, SceneFlow flow, List<PastTurn> history,
			int currentScene, String userUtterance, long sessionSeed, int turnNumber) {
		List<Message> messages = promptAssembler.assemble(card, intensity, flow, history, currentScene, userUtterance);
		String lastReason = null;
		// 출력 검사는 통과했지만 1단계 말씨(존댓말)를 어긴 응답 — 다시 뽑아도 고쳐지지 않으면 이걸 쓴다.
		// 말씨는 연기 품질 문제라 이것 때문에 세션을 시스템 오류로 끝내지 않는다
		ComplainantReply impoliteFallback = null;
		for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
			// 같은 세션·턴·시도는 같은 시드 → 세션 시드만 있으면 재현할 수 있다
			long seed = sessionSeed + (turnNumber * 10L) + attempt;
			String content = inferenceClient.complete(new ChatRequest(messages, ACTING_SLOT, temperature, seed,
					maxTokens, ComplainantPromptAssembler.SCHEMA_NAME, ComplainantPromptAssembler.SCHEMA, sampling));
			ParsedReply parsed = parse(content);
			if (parsed == null) {
				lastReason = "응답 형식 오류";
			} else {
				// 판정 근거도 화면에 보이는 모델 출력이므로 같은 검사를 거친다
				OutputChecker.Result result = outputChecker.check(parsed.line());
				OutputChecker.Result reasonResult = outputChecker.check(parsed.judgementReason());
				if (result.passed() && reasonResult.passed()) {
					ComplainantReply reply = new ComplainantReply(parsed.judgement(), parsed.judgementReason(),
							parsed.line(), attempt);
					if (intensity.level() > 1 || SpeechLevel.isPolite(parsed.line()) || attempt == MAX_ATTEMPTS) {
						return reply;
					}
					log.info("1단계 말씨 어김 — 고쳐 달라고 다시 생성: turn={}, attempt={}", turnNumber, attempt);
					impoliteFallback = reply;
					// 시드만 바꿔 다시 뽑으면 같은 말투가 되풀이됐다(2026-12-17 실측). 어긴 응답과 고칠 점을 대화에 붙여
					// 같은 뜻을 존댓말로 다시 말하게 한다. 이 두 메시지는 이번 시도에만 쓰고 대화 기록에는 남지 않는다
					// 앞 요청에 넘긴 목록은 건드리지 않고 새 목록을 만든다
					List<Message> corrected = new java.util.ArrayList<>(messages);
					corrected.add(Message.assistant(content));
					corrected.add(Message.user(SPEECH_LEVEL_CORRECTION));
					messages = List.copyOf(corrected);
					continue;
				}
				lastReason = result.passed() ? "판정 근거: " + reasonResult.reason() : result.reason();
			}
			// 걸린 대사 원문은 로그에 남기지 않는다 — 금칙 표현을 로그로 퍼뜨리지 않기 위함
			log.warn("출력 검사 실패: turn={}, attempt={}, reason={}", turnNumber, attempt, lastReason);
		}
		if (impoliteFallback != null) {
			// 다시 뽑은 응답이 출력 검사에 걸렸다 — 안전한 앞 응답(말씨만 어김)을 쓴다
			return impoliteFallback;
		}
		throw new OutputRejectedException(lastReason);
	}

	/**
	 * 캐시 예열 — 첫 턴 프롬프트의 앞부분(시스템 프롬프트 + 직원 발화 표지 직전)을 슬롯 0에 미리 올려 첫 턴 지연을 줄인다.
	 * 실패해도 무시한다.
	 */
	public void warmup(ScenarioCard card, Intensity intensity, SceneFlow flow) {
		try {
			inferenceClient.warmup(promptAssembler.warmup(card, intensity, flow), ACTING_SLOT);
		} catch (RuntimeException e) {
			log.warn("연기 프롬프트 캐시 예열 실패(무시): {}", e.getMessage());
		}
	}

	private record ParsedReply(SceneJudgement judgement, String judgementReason, String line) {
	}

	/** 스키마 모양의 JSON에서 판정·근거·대사를 꺼낸다. 형식이 깨졌으면 null */
	private ParsedReply parse(String content) {
		try {
			JsonNode node = jsonMapper.readTree(content);
			JsonNode judgementNode = node.get(ComplainantPromptAssembler.JUDGEMENT_KEY);
			JsonNode reasonNode = node.get(ComplainantPromptAssembler.JUDGEMENT_REASON_KEY);
			JsonNode line = node.get(ComplainantPromptAssembler.LINE_KEY);
			if (judgementNode == null || !judgementNode.isString() || reasonNode == null || !reasonNode.isString()
					|| line == null || !line.isString()) {
				return null;
			}
			SceneJudgement judgement = SceneJudgement.fromLabel(judgementNode.asString().strip()).orElse(null);
			if (judgement == null) {
				return null;
			}
			String text = line.asString().strip();
			if (text.isEmpty() || text.length() > ComplainantPromptAssembler.MAX_LINE_CHARS) {
				return null;
			}
			// 상대(직원) 표지를 그대로 따라 쓴 응답은 역할 혼동이다 — 민원인 목소리로 직원 말을 읽게 되므로 형식 오류로 본다
			if (text.replaceAll("\\s+", "").startsWith(ComplainantPromptAssembler.EMPLOYEE_LABEL)) {
				return null;
			}
			String reason = reasonNode.asString().strip();
			if (reason.length() > ComplainantPromptAssembler.MAX_JUDGEMENT_REASON_CHARS) {
				reason = reason.substring(0, ComplainantPromptAssembler.MAX_JUDGEMENT_REASON_CHARS);
			}
			if (reason.isEmpty()) {
				return null;
			}
			return new ParsedReply(judgement, reason, text);
		} catch (JacksonException e) {
			return null;
		}
	}

	/** 재시도까지 출력 검사를 통과하지 못했다 */
	public static class OutputRejectedException extends RuntimeException {
		public OutputRejectedException(String reason) {
			super("출력 검사 재시도 실패: " + reason);
		}
	}
}
