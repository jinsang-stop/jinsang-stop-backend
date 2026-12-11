package com.jinsangstop.demo;

import com.jinsangstop.auth.domain.UserAccount;
import com.jinsangstop.auth.domain.UserAccountRepository;
import com.jinsangstop.card.domain.CardType;
import com.jinsangstop.card.domain.ScenarioCard;
import com.jinsangstop.card.domain.ScenarioCardRepository;
import com.jinsangstop.card.domain.TrainingLength;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 시연용 학습 기록 — 시연 계정 하나와, 그 계정이 지난 2주 동안 연습한 것처럼 보이는 끝난 훈련들을 넣는다.
 * 성장 기록 그래프(실패 → 점점 빨리 진정)와 리포트를 처음부터 보여 주기 위한 것이다.
 *
 * <p>DEMO_SEED_ENABLED=true일 때만 돈다. 시연 계정이 이미 있으면 아무것도 하지 않는다(여러 번 켜도 한 번만 들어간다).
 * 실제 사용자 데이터와 섞이지 않도록 시연 계정에만 넣는다. 지우려면 그 계정의 세션·턴과 계정을 지우면 된다.
 */
@Component
@ConditionalOnProperty(name = "jinsangstop.demo.seed-enabled", havingValue = "true")
public class DemoHistorySeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DemoHistorySeeder.class);

	/** 한 턴의 판정 */
	private enum Verdict { PASSED, NOT_YET }

	/** 장면별 대사 묶음 — 잘한 응대·못한 응대와 그에 대한 손님 반응 */
	private record SceneLines(String goodEmployee, String goodReply, String badEmployee, String badReply) {
	}

	/** 카드 이름 → 장면별 대사 */
	private static final java.util.Map<String, List<SceneLines>> LINES = java.util.Map.of(
			"영수증 없는 도시락 환불", List.of(
					new SceneLines("불편을 드려 정말 죄송합니다. 상한 도시락을 드셨으면 많이 놀라셨겠어요.",
							"놀란 정도가 아니죠! 단골한테 이런 걸 팔아요?",
							"영수증 있으세요?",
							"지금 저 의심하는 거예요? 상한 걸 판 게 문제지!"),
					new SceneLines("영수증이 없으면 구매 내역을 확인해야 해서 바로 현금 환불은 어렵습니다. 카드 결제 내역으로 확인해 드릴게요.",
							"출근 늦는데… 그럼 빨리 확인해 줘요.",
							"그냥 환불해 드릴게요.",
							"진작 그럴 것이지. 근데 왜 이렇게 오래 걸려요?"),
					new SceneLines("결제하신 카드만 알려 주시면 1분 안에 조회해서 바로 환불 도와드리겠습니다.",
							"알았어요. 이 카드예요. 빨리 해 줘요.",
							"규정이라서 어쩔 수 없어요.",
							"규정, 규정! 다른 지점은 그냥 해 주던데요?")),
			"주문 실수 음료 재제조와 보상 요구", List.of(
					new SceneLines("주문하신 음료와 다르게 나와서 오래 기다리시게 했네요. 정말 죄송합니다.",
							"그래서요? 제 점심시간은 누가 책임져요?",
							"다시 만들어 드리면 되잖아요.",
							"사과부터 하세요. 왜 잘못 나왔는지도 설명 없이요?"),
					new SceneLines("죄송하지만 무료 음료 쿠폰은 매장 규정상 드릴 수가 없습니다.",
							"규정이요? 그 규정을 제가 왜 알아야 되는데요?",
							"네, 쿠폰 드릴게요.",
							"그럼 두 장 주세요. 저 이십 분이나 기다렸어요."),
					new SceneLines("지금 바로 제일 먼저 다시 만들어 드리겠습니다. 쿠폰은 어려운 점 양해 부탁드립니다.",
							"…알겠어요. 빨리 만들어 주세요.",
							"그건 제가 어떻게 할 수가 없어요.",
							"그럼 누가 할 수 있는데요? 점장 불러 주세요.")));

	/** 연습 한 번의 설계 — 며칠 전, 진정했는지, 장면마다 몇 번 만에 넘겼는지, 실력(점수 기준) */
	private record Practice(String cardName, int intensity, int daysAgo, boolean calmed, int[] triesPerScene, int skill) {
	}

	private static final List<Practice> HISTORY = List.of(
			// 카드 1, 강도 1 — 두 번 실패하다가 점점 빨리 진정시킨다
			new Practice("영수증 없는 도시락 환불", 1, 13, false, new int[] {3, 4}, 1),
			new Practice("영수증 없는 도시락 환불", 1, 11, false, new int[] {2, 3}, 2),
			new Practice("영수증 없는 도시락 환불", 1, 9, true, new int[] {2, 3, 2}, 2),
			new Practice("영수증 없는 도시락 환불", 1, 6, true, new int[] {2, 2, 1}, 3),
			new Practice("영수증 없는 도시락 환불", 1, 3, true, new int[] {1, 2, 1}, 3),
			new Practice("영수증 없는 도시락 환불", 1, 1, true, new int[] {1, 1, 1}, 4),
			// 카드 1, 강도 2 — 강도를 올려 한 번 실패, 한 번 진정
			new Practice("영수증 없는 도시락 환불", 2, 2, false, new int[] {2, 4}, 2),
			new Practice("영수증 없는 도시락 환불", 2, 0, true, new int[] {1, 2, 2}, 3),
			// 카드 2, 강도 1
			new Practice("주문 실수 음료 재제조와 보상 요구", 1, 10, false, new int[] {4, 3}, 1),
			new Practice("주문 실수 음료 재제조와 보상 요구", 1, 7, true, new int[] {2, 2, 2}, 2),
			new Practice("주문 실수 음료 재제조와 보상 요구", 1, 4, true, new int[] {1, 2, 1}, 3),
			new Practice("주문 실수 음료 재제조와 보상 요구", 1, 1, true, new int[] {1, 1, 1}, 4));

	private final UserAccountRepository userAccountRepository;
	private final ScenarioCardRepository scenarioCardRepository;
	private final PasswordEncoder passwordEncoder;
	private final JdbcTemplate jdbcTemplate;
	private final TrainingLength trainingLength;
	private final Clock clock;
	private final String loginId;
	private final String password;
	private final String displayName;

	public DemoHistorySeeder(UserAccountRepository userAccountRepository, ScenarioCardRepository scenarioCardRepository,
			PasswordEncoder passwordEncoder, JdbcTemplate jdbcTemplate, TrainingLength trainingLength, Clock clock,
			@Value("${jinsangstop.demo.login-id:demo}") String loginId,
			@Value("${jinsangstop.demo.password:demo-pass-1234}") String password,
			@Value("${jinsangstop.demo.display-name:시연용}") String displayName) {
		this.userAccountRepository = userAccountRepository;
		this.scenarioCardRepository = scenarioCardRepository;
		this.passwordEncoder = passwordEncoder;
		this.jdbcTemplate = jdbcTemplate;
		this.trainingLength = trainingLength;
		this.clock = clock;
		this.loginId = loginId;
		this.password = password;
		this.displayName = displayName;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (userAccountRepository.existsByLoginId(loginId)) {
			log.info("시연 계정 '{}'이 이미 있어 학습 기록을 넣지 않는다", loginId);
			return;
		}
		UserAccount user = userAccountRepository.save(
				UserAccount.create(loginId, passwordEncoder.encode(password), displayName));
		LocalDateTime today = LocalDateTime.now(clock).withHour(10).withMinute(0).withSecond(0).withNano(0);
		int sessions = 0;
		for (Practice practice : HISTORY) {
			ScenarioCard card = scenarioCardRepository.findAllByCardTypeOrderByIdAsc(CardType.OFFICIAL).stream()
					.filter(c -> c.getName().equals(practice.cardName()))
					.findFirst().orElse(null);
			if (card == null) {
				continue;
			}
			insertSession(user.getId(), card, practice, today.minusDays(practice.daysAgo()).plusHours(sessions % 5));
			sessions++;
		}
		log.info("시연 계정 '{}'에 학습 기록 {}건을 넣었다", loginId, sessions);
	}

	private void insertSession(long userId, ScenarioCard card, Practice practice, LocalDateTime startedAt) {
		List<SceneLines> lines = LINES.get(card.getName());
		int limit = trainingLength.turnLimit(card);
		// 턴 순서 만들기 — 장면마다 (tries-1)번 미달 뒤 통과. 실패면 턴 상한까지 미달로 채운다
		List<int[]> plan = new java.util.ArrayList<>(); // {장면, 통과면 1}
		for (int scene = 1; scene <= practice.triesPerScene().length; scene++) {
			int tries = practice.triesPerScene()[scene - 1];
			for (int t = 1; t <= tries; t++) {
				boolean pass = t == tries && (practice.calmed() || scene < practice.triesPerScene().length);
				plan.add(new int[] {scene, pass ? 1 : 0});
			}
		}
		// 턴 상한을 줄인 시연 모드에서도 성공 기록은 상한 안에 들어오게, 앞쪽 미달 턴부터 덜어 낸다
		while (practice.calmed() && plan.size() > Math.max(limit - 1, practice.triesPerScene().length)) {
			int notYet = -1;
			for (int i = 0; i < plan.size(); i++) {
				if (plan.get(i)[1] == 0) {
					notYet = i;
					break;
				}
			}
			if (notYet < 0) {
				break;
			}
			plan.remove(notYet);
		}
		if (!practice.calmed()) {
			int lastScene = practice.triesPerScene().length;
			while (plan.size() < limit) {
				plan.add(new int[] {lastScene, 0});
			}
			plan = plan.subList(0, limit);
		}
		int turnCount = plan.size();
		LocalDateTime endedAt = startedAt.plusSeconds(40L * turnCount + 20);
		String status = practice.calmed() ? "CALMED" : "TURN_LIMIT_REACHED";
		jdbcTemplate.update("""
				INSERT INTO training_session (user_id, card_id, intensity, status, active_slot, turn_count, started_at,
				  last_activity_at, ended_at, acting_seed, turns_to_calm, current_scene)
				VALUES (?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, ?, ?)""",
				userId, card.getId(), practice.intensity(), status, turnCount, startedAt, endedAt, endedAt,
				startedAt.hashCode(), practice.calmed() ? turnCount : null, plan.get(turnCount - 1)[0]);
		Long sessionId = jdbcTemplate.queryForObject(
				"SELECT MAX(id) FROM training_session WHERE user_id = ?", Long.class, userId);

		for (int i = 0; i < turnCount; i++) {
			int scene = plan.get(i)[0];
			boolean pass = plan.get(i)[1] == 1;
			boolean calmedTurn = practice.calmed() && i == turnCount - 1;
			SceneLines l = lines.get(Math.min(scene, lines.size()) - 1);
			// 점수 — 잘한 턴은 실력만큼, 못한 턴은 그보다 낮게. 1~5로 자른다
			int base = pass ? practice.skill() + 1 : practice.skill() - 1;
			int emotional = clamp(base + (i % 2));
			int empathy = clamp(pass && scene == 1 ? base + 1 : base);
			int boundary = clamp(pass && scene >= 2 ? base + 1 : base - (scene >= 2 ? 1 : 0));
			jdbcTemplate.update("""
					INSERT INTO utterance_turn (session_id, turn_number, user_transcript, complainant_line, calmed, created_at,
					  score_status, emotional_stability_score, emotional_stability_reason,
					  empathy_acknowledgement_score, empathy_acknowledgement_reason, boundary_setting_score, boundary_setting_reason,
					  scene_order, judgement, judgement_reason)
					VALUES (?, ?, ?, ?, ?, ?, 'SCORED', ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
					sessionId, i + 1, pass ? l.goodEmployee() : l.badEmployee(), pass ? l.goodReply() : l.badReply(),
					calmedTurn, startedAt.plusSeconds(40L * (i + 1)),
					emotional, emotional >= 4 ? "목소리를 높이지 않고 차분하게 말했어요." : "말이 빨라지고 방어적으로 들렸어요.",
					empathy, empathy >= 4 ? "손님의 불편을 먼저 인정했어요." : "손님 감정을 받아주는 말이 없었어요.",
					boundary, boundary >= 4 ? "안 되는 것은 분명히 말하고 대안을 냈어요." : "요구에 끌려가거나 기준을 흐렸어요.",
					scene, pass ? "PASSED" : "NOT_YET",
					pass ? "이 장면에서 넘어야 할 기준을 충족했어요." : "기준에 필요한 말이 빠져 손님이 더 몰아붙였어요.");
		}
	}

	private static int clamp(int score) {
		return Math.max(1, Math.min(5, score));
	}
}
