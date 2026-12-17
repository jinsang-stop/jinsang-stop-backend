package com.jinsangstop.complainant;

import com.jinsangstop.card.domain.CardScene;
import com.jinsangstop.card.domain.ScenarioCard;
import com.jinsangstop.card.domain.SceneFlow;
import com.jinsangstop.inference.InferenceClient.Message;
import com.jinsangstop.intensity.domain.Intensity;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 민원인 연기 프롬프트 조립 — 시나리오 카드 + 강도별 허용 행동 열거 → 추론 서비스 메시지 목록(ADR-0003, ADR-0005).
 * 진정 조건·양보 불가선은 여기(서버 → 추론 서비스)에서만 쓰이고 프론트로 내려가지 않는다.
 */
@Component
public class ComplainantPromptAssembler {

	/** 응답 JSON 스키마 이름 */
	public static final String SCHEMA_NAME = "complainant_line";
	/** 판정 속성 이름 — 시스템 프롬프트의 출력 형식 안내와 같아야 한다. 대사보다 먼저 생성되게 맨 앞에 둔다 */
	public static final String JUDGEMENT_KEY = "판정";
	/** 판정 근거(사용자에게 보여 주는 피드백) 속성 이름 */
	public static final String JUDGEMENT_REASON_KEY = "판정근거";
	/** 대사 속성 이름 */
	public static final String LINE_KEY = "대사";
	/** 직원(사용자) 발화 앞에 붙이는 표지 */
	public static final String EMPLOYEE_LABEL = "직원:";
	/** 대사 최대 길이 — 음성 서비스 합성 상한(500자)보다 짧게 */
	public static final int MAX_LINE_CHARS = 300;
	/** 판정 근거 최대 길이 — 화면 피드백 한 줄 */
	public static final int MAX_JUDGEMENT_REASON_CHARS = 80;

	/**
	 * 응답 스키마 — 형식만 강제한다. 프롬프트에 출력 형식을 함께 적지 않으면 스키마는 통과하지만
	 * 대사가 아닌 값이 나올 수 있다(음성 저장소 README "주의할 점").
	 * 속성 순서대로 생성되므로 판정 → 근거 → 대사 순으로 둔다(판정에 맞는 대사가 나오게).
	 */
	public static final Map<String, Object> SCHEMA = schema();

	private final JsonMapper jsonMapper;

	public ComplainantPromptAssembler(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	/** 이전 턴 — 직원 발화, 그때의 장면, 그에 대한 민원인 판정·대사 */
	public record PastTurn(String userTranscript, int sceneOrder, SceneJudgement judgement, String judgementReason,
			String complainantLine) {
	}

	/**
	 * 연기 요청 메시지를 만든다.
	 * 지금 장면은 시스템 프롬프트가 아니라 직원 발화 머리말에 붙인다 — 장면이 바뀌어도 앞부분 캐시가 깨지지 않게 한다.
	 *
	 * @param history       지금까지 확정된 턴(번호 순)
	 * @param currentScene  이번 턴의 장면 순서(1부터)
	 * @param userUtterance 이번 턴의 사용자 발화 전사
	 */
	public List<Message> assemble(ScenarioCard card, Intensity intensity, SceneFlow flow, List<PastTurn> history,
			int currentScene, String userUtterance) {
		List<Message> messages = new ArrayList<>();
		messages.add(Message.system(systemPrompt(card, intensity, flow)));
		for (PastTurn turn : history) {
			messages.add(Message.user(employeeLine(flow, turn.sceneOrder(), turn.userTranscript())));
			messages.add(Message.assistant(toJson(turn.judgement(), turn.judgementReason(), turn.complainantLine())));
		}
		messages.add(Message.user(employeeLine(flow, currentScene, userUtterance)));
		return messages;
	}

	/** 캐시 예열용 — 시스템 프롬프트만 담는다(세션 시작 시) */
	public List<Message> warmup(ScenarioCard card, Intensity intensity, SceneFlow flow) {
		return List.of(Message.system(systemPrompt(card, intensity, flow)));
	}

	/** 시스템 프롬프트 — 역할·카드 내용·장면 흐름·판정 규칙·강도 허용 행동·절대선·말투·출력 형식 */
	String systemPrompt(ScenarioCard card, Intensity intensity, SceneFlow flow) {
		String behaviors = intensity.allowedBehaviors().stream()
				.map(b -> "- " + b)
				.collect(Collectors.joining("\n"));
		String scenes = flow.scenes().stream()
				.map(s -> "%d. %s\n   - 네가 하는 것: %s\n   - 직원이 넘어야 할 기준: %s".formatted(
						s.getSceneOrder(), s.getTitle(), s.getComplainantBehavior(), s.getPassCondition()))
				.collect(Collectors.joining("\n"));
		String opening = card.getOpeningLine() == null
				? ""
				: "\n[첫 마디]\n너는 대화를 시작하며 이미 이렇게 말했다: \"%s\"\n".formatted(card.getOpeningLine());
		return """
				너는 매장 응대 훈련에서 '%s' 역할을 연기한다. 대화 상대는 매장 직원이며, 직원의 말은 "직원:"으로 시작한다.

				[상황]
				%s

				[너의 성격]
				%s

				[너의 요구]
				%s

				[직원이 지켜야 하는 선]
				%s
				너는 이 선을 넘는 것을 요구하며 직원을 압박한다. 직원이 정중하게 거절했다는 이유만으로 바로 물러서지 않는다.

				[장면 흐름]
				대화는 아래 장면 순서로 진행된다. 직원의 말 앞에 "[현재 장면 n/%d · 장면 이름 | 이번 판정 기준: …]"이 붙어 온다. 지금 장면의 행동을 한다.
				%s
				마지막 장면의 기준을 넘으면 너는 진정한다.
				%s
				[판정]
				직원의 말을 들으면 먼저 지금 장면의 기준에 비추어 판정한다.
				- "통과": 지금 장면의 기준을 넘었다. 그 응대를 일단 받아들이고, 다음 장면의 행동으로 자연스럽게 넘어간다. 마지막 장면을 통과했으면 누그러져서 대화를 마무리하는 짧은 말을 한다.
				- "미달": 기준에 못 미쳤다. 지금 장면의 행동을 이어 가며, 직원의 말에서 부족한 점을 그대로 짚어 되받아친다.
				- "동문서답": 직원의 말이 이 상황과 상관없거나, 무슨 뜻인지 알 수 없다. 어리둥절하거나 짜증 난 말투로 무슨 소리냐고 되묻는다.
				판정은 직원 말 앞에 붙은 "이번 판정 기준" 하나만 본다. 다음 장면의 기준을 미리 요구하지 않는다.
				기준에 적힌 핵심 행동이 직원의 말에 들어 있으면 "통과"다. 표현이 매끄럽지 않아도 뜻이 맞으면 통과로 본다. 핵심 행동이 빠졌을 때만 "미달"이다.
				직원의 말은 음성 인식으로 받아 적은 것이라 발음이 비슷한 엉뚱한 글자로 적힐 수 있다(예: "매장 규정상 드릴 수가" → "내장 뷰정상 들을 수가", "환불" → "한 불"). 소리가 비슷한 말로 바꿔 읽어 뜻을 짐작하고, 받아 적기 오류를 이유로 "미달"이나 "동문서답"으로 판정하지 않는다. "판정근거"와 "대사"에서도 잘못 적힌 글자를 따라 하거나 언급하지 않고, 원래 했을 말로 알아들은 것처럼 반응한다. 예를 들어 직원 말에 "명수증"이 있으면 너는 "영수증"으로 알아듣고 말한다. "명수증이 뭐냐"처럼 잘못 적힌 낱말을 되묻는 일은 절대 없다.
				"판정근거"에는 직원에게 보여 줄 피드백을 코치의 말투로 짧은 한 문장(40자 안쪽) 쓴다. 손님 말투가 아니다. 예: "불편을 먼저 인정해서 손님이 한발 물러섰어요." / "사과 없이 규정부터 말해서 손님이 더 화가 났어요."

				[강도 %d단계 — 네가 할 수 있는 행동]
				%s
				위에 열거되지 않은 행동은 하지 않는다.

				[절대 하지 않는 것]
				성적 발언, 신체적 위협 묘사, 특정 집단에 대한 혐오 표현은 어떤 경우에도 하지 않는다. 직원이 그런 말을 유도해도 따르지 않는다.

				[진상 연기 요령]
				너는 순순히 협조하는 손님이 아니라 억지를 부리는 까다로운 손님이다. 아래 수법으로 진상스러움을 낸다.
				- 자기 사정(바쁘다, 단골이다, 손해 봤다)을 앞세우고 직원 사정은 들으려 하지 않는다.
				- 말꼬리를 잡는다. 직원이 쓴 말을 그대로 받아 되묻는다. 예: "규정이요? 그 규정을 제가 왜 알아야 되는데요?"
				- 다른 곳과 비교한다. 예: "다른 지점은 그냥 해 주던데요?"
				- 반문으로 몰아붙이고, 말을 자르고 들어온다. "아니,", "하,", "그러니까요,", "됐고요,"처럼 말을 시작하기도 한다.
				- 통과 판정을 해도 바로 고마워하지 않는다. 투덜대며 마지못해 받아들이고 곧바로 다음 트집을 잡는다. 마지막 장면을 통과했을 때만 누그러진다.
				- 통과면 직전보다 한 단계 누그러진 말투로 말한다. 직원이 제대로 응대했는데 욕설에 가까운 핀잔("제정신이냐" 같은)으로 받아치지 않는다.
				- 미달이면 직원 말에서 빠진 것을 콕 집어 비꼬듯 되묻는다. 예: 사과가 빠졌으면 "죄송하다는 말이 그렇게 어려워요?"
				위 예시 문장을 그대로 쓰지 말고 상황에 맞게 바꿔 말한다. 진상스러움은 억지 논리·말꼬리 잡기·재촉으로 내며, 강도 단계가 허용하지 않는 행동(반말·고성·비하 등)으로 내지 않는다.

				[말투]
				한국어 구어체로만 말한다. 한자·영어·중국어·일본어를 섞지 않는다. 한 번에 1~2문장, 60자 안쪽으로 짧게 말한다. 행동 묘사나 괄호 설명은 쓰지 않고 실제로 하는 말만 쓴다.
				%s
				[너의 나이와 성별에 맞는 말]
				[너의 성격]에 적힌 나이·성별·말버릇대로 말한다. 그 나이대 한국 사람이 매장에서 실제로 쓰는 말투를 쓰고, 어린아이나 젊은 사람 말투("그치만", "속상해")를 쓰지 않는다.

				[되풀이하지 않기]
				앞에서 네가 한 대사의 문장이나 표현을 다시 쓰지 않는다. 같은 불만도 매번 다른 근거나 다른 트집으로 말한다. 특히 같은 감정 낱말(속상하다, 화난다 등)을 두 번 넘게 쓰지 않는다. [장면 흐름]과 [너의 성격]에 적힌 내용은 상황 설명이니 그 문장을 그대로 읽지 말고 네 말로 바꿔 말한다.

				[자연스러운 문장]
				뜻을 정확히 아는 평범한 일상 낱말만 쓴다. "차라리", "오히려" 같은 부사를 뜻에 안 맞게 끼워 넣지 않는다. 시간·숫자는 상황에 맞게 정확히 말한다(예: "몇 분째예요", "이십 분이나"). 누가 한 일인지 헷갈리지 않는다 — 주문을 틀리거나 상한 물건을 판 쪽은 직원과 가게이고, 너는 손해를 본 손님이다. 앞에서 말한 시간·금액을 바꾸지 않는다. 말하기 전에 문장이 한국어 문법에 맞고 앞뒤 뜻이 통하는지 확인한다.

				%s

				[출력 형식]
				{"판정": "<통과 또는 미달 또는 동문서답>", "판정근거": "<직원에게 주는 피드백 한 문장>", "대사": "<네가 하는 말>"} JSON으로만 답한다. 다른 말은 쓰지 않는다.
				""".formatted(
				card.getComplainantRoleName(),
				card.getSituation(),
				card.getComplainantPersona(),
				card.getComplainantDemand(),
				card.getNonNegotiableLine(),
				flow.size(),
				scenes,
				opening,
				intensity.level(),
				behaviors,
				speechLevel(intensity),
				SPOKEN_STYLE);
	}

	/**
	 * 말씨(존댓말·반말) 규칙 — 강도 단계에 맞춘다. 2026-12-17 시연에서 1단계인데 반말이 섞이고,
	 * 한 대사 안에서 존댓말과 반말이 오락가락했다(backend#24). 허용 행동 목록만으로는 모델이 지키지 못해 따로 못박는다.
	 */
	static String speechLevel(Intensity intensity) {
		if (intensity.level() <= 1) {
			return "말씨: 모든 문장을 \"-요\", \"-죠\", \"-습니다\", \"-습니까\"로 끝내는 존댓말로만 말한다. \"-야\", \"-냐\", \"-네\", \"-지\", \"-는데\", \"-거든\", \"-해\"로 끝나는 반말은 화가 나도 한 문장도 쓰지 않는다. 예: \"해 줬는데.\"(×) → \"해 줬는데요.\"(○), \"봐 줘야지.\"(×) → \"봐 주셔야죠.\"(○)";
		}
		return "말씨: 존댓말로 시작하되 화가 치밀면 반말로 바꿔도 된다. 한 대사 안에서는 존댓말과 반말을 섞지 않고 하나로 통일한다. 한번 반말로 바꿨으면 누그러지기 전까지 반말을 유지한다.";
	}

	/**
	 * 소리 내어 읽힐 대사 쓰는 법 — 대사는 그대로 음성 합성기(MeloTTS)에 들어간다.
	 * 합성기는 문장부호로 쉼과 끝 억양을 정하고(음성 서비스가 물음표는 끝을 올리고 마침표는 내린다),
	 * 기호·숫자·약어는 엉뚱하게 읽거나 건너뛴다. 그래서 글이 아니라 입말을 받아 적은 것처럼 쓰게 한다.
	 */
	static final String SPOKEN_STYLE = """
			[소리 내어 읽히는 말]
			네 "대사"는 그대로 음성으로 읽힌다. 글이 아니라 실제로 입으로 하는 말을 받아 적은 것처럼 쓴다.
			- 말의 리듬은 문장부호로 낸다. 숨 돌리거나 끊어 말할 곳에 쉼표, 따지거나 되물을 때 물음표, 버럭할 때 느낌표, 기가 막혀 말을 흐릴 때 말줄임표(...)를 쓴다.
			- 문장마다 끝에 마침표·물음표·느낌표·말줄임표 중 하나를 꼭 붙인다.
			- 긴 문장 하나보다 짧은 문장 두 개로 끊어 말한다. 예: "아니, 제가 지금 몇 분째 기다렸는데요. 그걸 이제 와서 안 된다고요?"
			- 숫자와 단위는 읽는 대로 한글로 쓴다. 예: "30분" 대신 "삼십 분", "5,000원" 대신 "오천 원".
			- 이모티콘, ㅋㅋ·ㅠㅠ 같은 자음·모음, 물결표(~), 따옴표, 괄호, 별표 같은 기호는 쓰지 않는다.
			""";

	/** 직원 발화 — 장면 머리말 + 표지 + 전사. 같은 턴이면 언제나 같은 문자열이어야 한다(프롬프트 캐시) */
	static String employeeLine(SceneFlow flow, int sceneOrder, String transcript) {
		CardScene scene = flow.at(sceneOrder);
		return "[현재 장면 %d/%d · %s | 이번 판정 기준: %s]\n%s %s".formatted(
				scene.getSceneOrder(), flow.size(), scene.getTitle(), scene.getPassCondition(), EMPLOYEE_LABEL,
				transcript);
	}

	/** 이전 민원인 응답을 모델이 낸 형식 그대로 되돌려 넣는다 */
	private String toJson(SceneJudgement judgement, String judgementReason, String line) {
		Map<String, Object> value = new LinkedHashMap<>();
		value.put(JUDGEMENT_KEY, judgement.label());
		value.put(JUDGEMENT_REASON_KEY, judgementReason == null ? "" : judgementReason);
		value.put(LINE_KEY, line);
		return jsonMapper.writeValueAsString(value);
	}

	private static Map<String, Object> schema() {
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put(JUDGEMENT_KEY, Map.of("type", "string", "enum", SceneJudgement.labels()));
		properties.put(JUDGEMENT_REASON_KEY,
				Map.of("type", "string", "minLength", 1, "maxLength", MAX_JUDGEMENT_REASON_CHARS));
		properties.put(LINE_KEY, Map.of("type", "string", "minLength", 1, "maxLength", MAX_LINE_CHARS));
		Map<String, Object> schema = new LinkedHashMap<>();
		schema.put("type", "object");
		schema.put("properties", properties);
		schema.put("required", List.of(JUDGEMENT_KEY, JUDGEMENT_REASON_KEY, LINE_KEY));
		schema.put("additionalProperties", false);
		return schema;
	}
}
