package com.jinsangstop.training.service;

import com.jinsangstop.card.domain.CardType;
import com.jinsangstop.card.domain.ScenarioCard;
import com.jinsangstop.card.domain.ScenarioCardRepository;
import com.jinsangstop.card.domain.SceneFlow;
import com.jinsangstop.card.domain.SceneFlowLoader;
import com.jinsangstop.complainant.ComplainantMood;
import com.jinsangstop.complainant.SceneJudgement;
import com.jinsangstop.voice.VoiceStyle;
import com.jinsangstop.common.config.AsyncConfig;
import com.jinsangstop.common.error.BusinessException;
import com.jinsangstop.common.error.ErrorCode;
import com.jinsangstop.complainant.ComplainantActor;
import com.jinsangstop.complainant.ComplainantActor.ComplainantReply;
import com.jinsangstop.complainant.ComplainantActor.OutputRejectedException;
import com.jinsangstop.complainant.ComplainantPromptAssembler.PastTurn;
import com.jinsangstop.inference.InferenceClient;
import com.jinsangstop.inference.InferenceServiceException;
import com.jinsangstop.intensity.domain.Intensity;
import com.jinsangstop.scoring.AttitudeScorer;
import com.jinsangstop.scoring.AttitudeScores;
import com.jinsangstop.training.domain.TrainingSession;
import com.jinsangstop.training.domain.TrainingSessionRepository;
import com.jinsangstop.training.domain.TrainingSessionStatus;
import com.jinsangstop.training.domain.UtteranceTurn;
import com.jinsangstop.training.domain.UtteranceTurnRepository;
import com.jinsangstop.training.dto.TrainingSessionResponse;
import com.jinsangstop.training.dto.TurnScoreResponse;
import com.jinsangstop.training.dto.UtteranceTurnResponse;
import com.jinsangstop.voice.VoiceClient;
import com.jinsangstop.voice.VoiceServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 훈련 세션 시작과 발화 턴 처리를 담당한다.
 * 턴 하나: 전사(음성 서비스) → 민원인 연기(추론 서비스) → 출력 검사 → 합성(음성 서비스) → 저장.
 * 태도 3축 채점은 연기와 병렬로 돌린다(설정으로 연기 직후 순차 전환). 채점이 턴 응답보다 늦으면 끝나는 대로 저장한다.
 * 외부 호출(수 초)은 DB 트랜잭션 밖에서 하고, 결과를 저장하는 짧은 구간만 트랜잭션으로 묶는다.
 */
@Service
public class TrainingSessionService {

	private static final Logger log = LoggerFactory.getLogger(TrainingSessionService.class);

	/** 합성 음성 형식 — 음성 서비스는 16비트 PCM WAV를 돌려준다 */
	private static final String SYNTHESIZED_AUDIO_TYPE = "audio/wav";

	/**
	 * 목소리가 들리지 않았을 때 민원인이 되묻는 말 — 사람이 쓴 고정 문구다(ADR-0003).
	 * 모델을 부르지 않으므로 출력 검사가 필요 없고, 턴도 소모하지 않는다.
	 */
	static final List<String> UNHEARD_LINES = List.of(
			"네? 잘 안 들려요. 좀 크게 말해 주세요.",
			"뭐라고요? 하나도 안 들리는데요. 다시 말해 봐요.",
			"아니, 들리게 말을 해야 알아듣죠. 다시요.",
			"지금 저한테 말한 거예요? 안 들리잖아요.",
			"하, 웅얼거리지 말고 똑바로 좀 말해 주세요.");

	private final TrainingSessionRepository trainingSessionRepository;
	private final UtteranceTurnRepository utteranceTurnRepository;
	private final ScenarioCardRepository scenarioCardRepository;
	private final SceneFlowLoader sceneFlowLoader;
	private final VoiceClient voiceClient;
	private final InferenceClient inferenceClient;
	private final ComplainantActor complainantActor;
	private final AttitudeScorer attitudeScorer;
	private final TransactionTemplate transactionTemplate;
	private final TaskExecutor turnExecutor;
	private final Clock clock;
	/** 이 시간 동안 아무 턴도 없으면 방치된 세션으로 보고 다음 시작 요청 때 정리한다 */
	private final Duration idleTimeout;
	/** 세션 시작 시 연기 프롬프트 캐시 예열 여부 */
	private final boolean warmupEnabled;
	/** 채점 호출 시점 — 연기와 병렬, 또는 연기 응답 직후(합성 구간과 겹치게) */
	private final ScoringMode scoringMode;
	/** 합성이 끝난 뒤 채점 결과를 턴 응답에 싣기 위해 더 기다리는 최대 시간 */
	private final Duration scoreResponseWait;

	/** 채점 호출 시점(PRD v2 "채점 · 종료 · 강도 규칙") */
	public enum ScoringMode {
		/** 연기와 동시에 — PRD-v2의 원래 기본값. 시연 장비에서는 연기 생성을 늦춘다 */
		PARALLEL,
		/** 연기 응답 직후 — 연기 지연이 목표를 넘을 때 쓰는 전환 경로. 시연 장비 실측에 따라 현재 기본값 */
		SEQUENTIAL
	}

	public TrainingSessionService(TrainingSessionRepository trainingSessionRepository,
			UtteranceTurnRepository utteranceTurnRepository,
			ScenarioCardRepository scenarioCardRepository,
			SceneFlowLoader sceneFlowLoader,
			VoiceClient voiceClient,
			InferenceClient inferenceClient,
			ComplainantActor complainantActor,
			AttitudeScorer attitudeScorer,
			TransactionTemplate transactionTemplate,
			@Qualifier(AsyncConfig.TURN_EXECUTOR) TaskExecutor turnExecutor,
			Clock clock,
			@Value("${jinsangstop.training.idle-timeout}") Duration idleTimeout,
			@Value("${jinsangstop.acting.warmup-enabled}") boolean warmupEnabled,
			@Value("${jinsangstop.scoring.mode}") ScoringMode scoringMode,
			@Value("${jinsangstop.scoring.response-wait}") Duration scoreResponseWait) {
		this.trainingSessionRepository = trainingSessionRepository;
		this.utteranceTurnRepository = utteranceTurnRepository;
		this.scenarioCardRepository = scenarioCardRepository;
		this.sceneFlowLoader = sceneFlowLoader;
		this.voiceClient = voiceClient;
		this.inferenceClient = inferenceClient;
		this.complainantActor = complainantActor;
		this.attitudeScorer = attitudeScorer;
		this.transactionTemplate = transactionTemplate;
		this.turnExecutor = turnExecutor;
		this.clock = clock;
		this.idleTimeout = idleTimeout;
		this.warmupEnabled = warmupEnabled;
		this.scoringMode = scoringMode;
		this.scoreResponseWait = scoreResponseWait;
	}

	/**
	 * 훈련 세션을 시작한다.
	 * 1) 카드 확인 → 2) 음성·추론 서비스 준비 확인 → 3) 진행 중 세션이 없을 때만 생성 → 4) 연기 프롬프트 캐시 예열(비동기).
	 */
	public TrainingSessionResponse start(Long userId, Long cardId, int intensityLevel) {
		ScenarioCard card = scenarioCardRepository.findByIdAndCardType(cardId, CardType.OFFICIAL)
				.orElseThrow(() -> new BusinessException(ErrorCode.CARD_NOT_FOUND));
		Intensity intensity = toIntensity(intensityLevel);

		// 음성 서비스와 추론 서비스가 둘 다 준비돼야 온전한 훈련 세션이다
		if (!voiceClient.isReady() || !inferenceClient.isReady()) {
			throw new BusinessException(ErrorCode.TRAINING_ENVIRONMENT_NOT_READY);
		}

		long actingSeed = ThreadLocalRandom.current().nextLong(1, Integer.MAX_VALUE);
		TrainingSession session;
		try {
			session = transactionTemplate.execute(status -> {
				LocalDateTime now = now();
				releaseIdleSessionOrRejectIfBusy(now);
				return trainingSessionRepository.saveAndFlush(
						TrainingSession.start(userId, cardId, intensityLevel, actingSeed, now));
			});
		} catch (DataIntegrityViolationException e) {
			// 두 요청이 동시에 들어와 둘 다 빈 자리를 본 경우 — active_slot 유니크 제약이 하나만 통과시킨다
			throw new BusinessException(ErrorCode.TRAINING_SESSION_BUSY);
		}

		SceneFlow flow = sceneFlowLoader.load(card);
		if (warmupEnabled) {
			// 사용자가 첫 마디를 하는 동안 슬롯 0에 카드·강도 프롬프트를 올려 둔다(ADR-0009)
			try {
				turnExecutor.execute(() -> complainantActor.warmup(card, intensity, flow));
			} catch (TaskRejectedException e) {
				// 세션은 이미 만들어졌다 — 예열은 성능 최적화일 뿐이므로 실패해도 시작을 막지 않는다
				log.warn("연기 프롬프트 캐시 예열을 실행기에 올리지 못했다(무시): {}", e.getMessage());
			}
		}
		// 민원인이 먼저 말을 건다 — 합성에 실패해도 시작은 막지 않는다(화면에 글로만 보인다)
		String openingLine = card.getOpeningLine();
		String openingAudio = null;
		if (openingLine != null && !openingLine.isBlank()) {
			try {
				ComplainantMood openingMood = ComplainantMood.fromKey(flow.at(1).getMood());
				openingAudio = Base64.getEncoder().encodeToString(
						voiceClient.synthesize(openingLine, openingMood.voice(card.voice())));
			} catch (VoiceServiceException e) {
				log.warn("첫 마디 합성 실패(글로만 보여 준다): {}", e.getMessage());
			}
		}
		return TrainingSessionResponse.of(session, card, flow, openingLine, openingAudio);
	}

	/**
	 * 진행 중인 세션이 있으면 거절한다. 단, 오래 방치된 세션이면 정리하고 자리를 비운다.
	 */
	private void releaseIdleSessionOrRejectIfBusy(LocalDateTime now) {
		Optional<TrainingSession> active = trainingSessionRepository.findByStatus(TrainingSessionStatus.IN_PROGRESS);
		if (active.isEmpty()) {
			return;
		}
		TrainingSession session = active.get();
		if (!session.isIdleLongerThan(idleTimeout, now)) {
			throw new BusinessException(ErrorCode.TRAINING_SESSION_BUSY);
		}
		log.info("방치된 훈련 세션 정리: sessionId={}, lastActivityAt={}", session.getId(), session.getLastActivityAt());
		session.abandon(now);
		trainingSessionRepository.saveAndFlush(session);
	}

	/**
	 * 발화 턴을 처리한다.
	 * 전사가 비면 턴을 소모하지 않는다. 외부 서비스 장애면 턴을 소모하지 않고 503 — 사용자가 다시 시도할 수 있다.
	 * 민원인 대사가 재시도까지 출력 검사를 통과하지 못하면 세션을 "시스템 오류로 중단"으로 끝낸다.
	 * 사용자 오디오와 합성 음성은 이 메서드 안에서만 존재하며 어디에도 저장하지 않는다(ADR-0006).
	 */
	public UtteranceTurnResponse submitTurn(Long userId, Long sessionId, byte[] audio, String contentType) {
		TrainingSession session = trainingSessionRepository.findByIdAndUserId(sessionId, userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.TRAINING_SESSION_NOT_FOUND));
		if (!session.isInProgress()) {
			throw new BusinessException(ErrorCode.TRAINING_SESSION_NOT_IN_PROGRESS);
		}
		if (audio.length == 0) {
			throw new BusinessException(ErrorCode.EMPTY_TRANSCRIPT);
		}
		ScenarioCard card = scenarioCardRepository.findById(session.getCardId())
				.orElseThrow(() -> new BusinessException(ErrorCode.CARD_NOT_FOUND));
		Intensity intensity = toIntensity(session.getIntensity());
		SceneFlow flow = sceneFlowLoader.load(card);

		long startedNanos = System.nanoTime();

		// 1) 전사
		String transcript = transcribe(audio, contentType, card.getTranscriptionHints()).strip();
		long transcribedNanos = System.nanoTime();
		// 빈 전사는 턴을 소모하지 않는다 — 턴 번호도, 소요 턴 수 계산용 turn_count도 그대로다.
		// 대신 민원인이 "안 들린다"고 되묻는다(정해 둔 문구, 저장하지 않음)
		if (transcript.isEmpty()) {
			return unheard(session, card);
		}

		int turnNumber = session.getTurnCount() + 1;
		int currentScene = session.getCurrentScene();
		List<UtteranceTurn> pastTurns = utteranceTurnRepository.findAllBySessionIdOrderByTurnNumberAsc(sessionId);
		List<PastTurn> history = pastTurns.stream()
				.map(t -> new PastTurn(t.getUserTranscript(), t.getSceneOrder(), t.getJudgement(),
						t.getJudgementReason(), t.getComplainantLine()))
				.toList();
		String previousComplainantLine = pastTurns.isEmpty() ? null : pastTurns.getLast().getComplainantLine();

		// 2) 채점 — 병렬 모드면 연기와 동시에 시작한다. 채점은 민원인이 이번에 무슨 말을 할지 모른다
		CompletableFuture<Optional<AttitudeScores>> scoring = scoringMode == ScoringMode.PARALLEL
				? startScoring(card, previousComplainantLine, transcript)
				: null;

		// 3) 민원인 연기 + 출력 검사
		ComplainantReply reply = act(session, card, intensity, flow, history, currentScene, transcript, turnNumber);
		long actedNanos = System.nanoTime();
		if (scoring == null) {
			// 순차 모드 — 연기 응답 직후 시작해 합성 구간과 겹치게 한다
			scoring = startScoring(card, previousComplainantLine, transcript);
		}

		// 4) 합성 — 출력 검사를 통과한 대사만 여기까지 온다
		// 감정 — 화면 표정과 합성 목소리를 같은 값으로 맞춘다
		ComplainantMood mood = moodOf(reply.judgement(), flow, currentScene, pastTurns);
		byte[] speech = synthesize(reply.line(), mood.voice(card.voice()));
		long synthesizedNanos = System.nanoTime();
		Optional<Optional<AttitudeScores>> scoredInTime = awaitScoring(scoring);

		// 5) 저장 + 종료 판정
		PersistedTurn persisted = transactionTemplate.execute(status -> {
			TrainingSession locked = trainingSessionRepository.findByIdForUpdate(sessionId)
					.orElseThrow(() -> new BusinessException(ErrorCode.TRAINING_SESSION_NOT_FOUND));
			// 처리하는 사이 세션이 끝났을 수 있으므로 잠근 뒤 다시 본다 — 끝났으면 이 턴 결과는 버린다
			if (!locked.isInProgress()) {
				throw new BusinessException(ErrorCode.TRAINING_SESSION_NOT_IN_PROGRESS);
			}
			LocalDateTime now = now();
			int number = locked.confirmTurn(now);
			int sceneOfTurn = locked.getCurrentScene();
			boolean passed = reply.judgement() == SceneJudgement.PASSED;
			// 마지막 장면을 통과하면 진정이다. 그 전 장면을 통과하면 다음 장면으로 간다
			boolean calmed = passed && flow.isLast(sceneOfTurn);
			boolean advanced = passed && !calmed;
			if (advanced) {
				locked.advanceScene(flow.size());
			}
			UtteranceTurn turn = UtteranceTurn.of(sessionId, number, transcript, reply.line(), calmed, sceneOfTurn,
					reply.judgement(), reply.judgementReason(), now);
			scoredInTime.ifPresent(result -> applyScoring(turn, result));
			UtteranceTurn savedTurn = utteranceTurnRepository.save(turn);
			// 진정했으면 진정 종료, 아니면 하드 턴 상한 도달 여부 — 끝나면 진행 중 자리가 비워진다
			if (locked.judgeEnd(calmed, flow.hardTurnLimit(), now)) {
				log.info("훈련 세션 종료: sessionId={}, reason={}, turnsToCalm={}", sessionId, locked.getStatus(),
						locked.getTurnsToCalm());
			}
			return new PersistedTurn(savedTurn, locked.getStatus(), locked.getTurnsToCalm(), locked.getCurrentScene(),
					advanced);
		});
		UtteranceTurn saved = persisted.turn();
		if (scoredInTime.isEmpty()) {
			// 채점이 턴 응답보다 늦다 — 끝나는 대로 저장한다. 프론트는 점수 조회 API로 다시 받는다
			int number = saved.getTurnNumber();
			scoring.thenAccept(result -> recordLateScore(sessionId, number, result));
		}

		// 턴 지연 측정 로그 — "말하기 끝내기" 요청 도착부터 민원인 음성 반환까지(서버 구간)
		log.info("턴 지연: sessionId={}, turn={}, totalMs={}, transcribeMs={}, actMs={}, actAttempts={}, synthesizeMs={}, scoring={}, scene={}, judgement={}",
				sessionId, saved.getTurnNumber(), millis(startedNanos, System.nanoTime()), millis(startedNanos, transcribedNanos),
				millis(transcribedNanos, actedNanos), reply.attempts(), millis(actedNanos, synthesizedNanos),
				saved.getScoreStatus(), saved.getSceneOrder(), reply.judgement());

		return new UtteranceTurnResponse(UtteranceTurnResponse.Kind.TURN, sessionId, saved.getTurnNumber(), transcript,
				reply.line(), saved.isCalmed(), reply.judgement(), reply.judgementReason(), persisted.currentScene(),
				persisted.sceneAdvanced(), mood.key(), Base64.getEncoder().encodeToString(speech), SYNTHESIZED_AUDIO_TYPE,
				TurnScoreResponse.from(saved), persisted.sessionStatus(), persisted.turnsToCalm());
	}

	/** 저장 트랜잭션 결과 — 저장된 턴, 종료 판정 후 세션 상태, 이 턴 뒤의 장면 */
	private record PersistedTurn(UtteranceTurn turn, TrainingSessionStatus sessionStatus, Integer turnsToCalm,
			int currentScene, boolean sceneAdvanced) {
	}

	/**
	 * 목소리가 안 들렸을 때의 응답 — 턴을 소모하지 않고, 민원인이 크게 말해 달라고 되묻는다.
	 * 정해 둔 문구를 합성할 뿐 저장하지 않는다. 합성이 실패하면 환경 문제로 본다(503, 턴 미소모).
	 */
	private UtteranceTurnResponse unheard(TrainingSession session, ScenarioCard card) {
		String line = UNHEARD_LINES.get(ThreadLocalRandom.current().nextInt(UNHEARD_LINES.size()));
		ComplainantMood mood = ComplainantMood.CONFUSED;
		byte[] speech = synthesize(line, mood.voice(card.voice()));
		log.info("목소리 안 들림: sessionId={}, turnCount={}", session.getId(), session.getTurnCount());
		return new UtteranceTurnResponse(UtteranceTurnResponse.Kind.UNHEARD, session.getId(), session.getTurnCount(),
				"", line, false, null, null, session.getCurrentScene(), false, mood.key(),
				Base64.getEncoder().encodeToString(speech), SYNTHESIZED_AUDIO_TYPE, null, session.getStatus(), null);
	}

	/**
	 * 이번 대사의 감정.
	 * 마지막 장면 통과(진정) → 진정, 장면 통과 → 누그러짐, 동문서답 → 어리둥절,
	 * 미달이 같은 장면에서 두 번 이상 이어지면 → 분노, 그 밖에는 장면의 기본 표정.
	 */
	static ComplainantMood moodOf(SceneJudgement judgement, SceneFlow flow, int currentScene,
			List<UtteranceTurn> pastTurns) {
		return switch (judgement) {
			case PASSED -> flow.isLast(currentScene) ? ComplainantMood.CALM : ComplainantMood.SOFTENING;
			case OFF_TOPIC -> ComplainantMood.CONFUSED;
			case NOT_YET -> {
				int streak = 1;
				for (int i = pastTurns.size() - 1; i >= 0; i--) {
					UtteranceTurn past = pastTurns.get(i);
					if (past.getSceneOrder() != currentScene || past.getJudgement() != SceneJudgement.NOT_YET) {
						break;
					}
					streak++;
				}
				yield streak >= 2 ? ComplainantMood.ANGRY : ComplainantMood.fromKey(flow.at(currentScene).getMood());
			}
		};
	}

	/**
	 * 사용자 중단 — 즉시 끝낸다. 처리 중이던 턴은 저장 단계에서 세션이 끝난 것을 보고 버려진다.
	 * 진행 중 자리가 비워져 바로 새 세션을 시작할 수 있다.
	 */
	public TrainingSessionResponse abort(Long userId, Long sessionId) {
		TrainingSession aborted = transactionTemplate.execute(status -> {
			TrainingSession owned = trainingSessionRepository.findByIdAndUserId(sessionId, userId)
					.orElseThrow(() -> new BusinessException(ErrorCode.TRAINING_SESSION_NOT_FOUND));
			TrainingSession locked = trainingSessionRepository.findByIdForUpdate(owned.getId())
					.orElseThrow(() -> new BusinessException(ErrorCode.TRAINING_SESSION_NOT_FOUND));
			if (!locked.isInProgress()) {
				throw new BusinessException(ErrorCode.TRAINING_SESSION_NOT_IN_PROGRESS);
			}
			locked.abort(now());
			log.info("훈련 세션 사용자 중단: sessionId={}, turnCount={}", sessionId, locked.getTurnCount());
			return locked;
		});
		return response(aborted);
	}

	/** 세션 상태 조회 — 새로고침 뒤 화면 복원용. 본인 세션만. */
	public TrainingSessionResponse get(Long userId, Long sessionId) {
		TrainingSession session = trainingSessionRepository.findByIdAndUserId(sessionId, userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.TRAINING_SESSION_NOT_FOUND));
		return response(session);
	}

	/**
	 * 내 진행 중 세션 — 브라우저를 닫아 세션 식별자를 잃어도 이어 하거나 중단할 수 있게 한다.
	 * 진행 중 세션이 없으면 빈 값.
	 */
	public Optional<TrainingSessionResponse> findCurrent(Long userId) {
		return trainingSessionRepository.findByUserIdAndStatus(userId, TrainingSessionStatus.IN_PROGRESS)
				.map(this::response);
	}

	/** 조회·중단 응답 — 장면 순서는 싣고 첫 마디는 싣지 않는다 */
	private TrainingSessionResponse response(TrainingSession session) {
		ScenarioCard card = cardOf(session);
		return TrainingSessionResponse.of(session, card, sceneFlowLoader.load(card));
	}

	private ScenarioCard cardOf(TrainingSession session) {
		return scenarioCardRepository.findById(session.getCardId())
				.orElseThrow(() -> new BusinessException(ErrorCode.CARD_NOT_FOUND));
	}

	/** 턴 점수 조회 — 채점이 턴 응답보다 늦게 끝났을 때 프론트가 다시 받는다. 본인 세션만. */
	public TurnScoreResponse getTurnScore(Long userId, Long sessionId, int turnNumber) {
		trainingSessionRepository.findByIdAndUserId(sessionId, userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.TRAINING_SESSION_NOT_FOUND));
		return utteranceTurnRepository.findBySessionIdAndTurnNumber(sessionId, turnNumber)
				.map(TurnScoreResponse::from)
				.orElseThrow(() -> new BusinessException(ErrorCode.TURN_NOT_FOUND));
	}

	/** 채점을 실행기에 올린다. AttitudeScorer는 예외를 던지지 않고 실패를 빈 값으로 돌려준다 */
	private CompletableFuture<Optional<AttitudeScores>> startScoring(ScenarioCard card, String previousComplainantLine,
			String transcript) {
		try {
			return CompletableFuture.supplyAsync(
					() -> attitudeScorer.score(card.getSituation(), previousComplainantLine, transcript), turnExecutor);
		} catch (TaskRejectedException e) {
			// 실행기 대기열이 가득 차면 채점을 포기하고 정보 없음으로 둔다 — 턴 진행은 막지 않는다
			log.warn("채점을 실행기에 올리지 못해 정보 없음으로 저장: {}", e.getMessage());
			return CompletableFuture.completedFuture(Optional.empty());
		}
	}

	/** 합성이 끝난 뒤 채점을 잠깐 더 기다린다. 제때 끝나면 결과, 아니면 빈 값 */
	private Optional<Optional<AttitudeScores>> awaitScoring(CompletableFuture<Optional<AttitudeScores>> scoring) {
		try {
			return Optional.of(scoring.get(scoreResponseWait.toMillis(), TimeUnit.MILLISECONDS));
		} catch (TimeoutException e) {
			return Optional.empty();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return Optional.empty();
		} catch (ExecutionException e) {
			return Optional.of(Optional.empty());
		}
	}

	/** 채점 결과를 턴에 반영한다 — 실패면 정보 없음 */
	private static void applyScoring(UtteranceTurn turn, Optional<AttitudeScores> result) {
		result.ifPresentOrElse(turn::applyScores, turn::markScoringFailed);
	}

	/** 늦게 끝난 채점을 저장한다. 그 사이 세션이 끝났어도 점수는 남긴다(리포트에 쓰인다) */
	private void recordLateScore(Long sessionId, int turnNumber, Optional<AttitudeScores> result) {
		try {
			transactionTemplate.executeWithoutResult(status -> utteranceTurnRepository
					.findBySessionIdAndTurnNumber(sessionId, turnNumber)
					.ifPresent(turn -> applyScoring(turn, result)));
		} catch (RuntimeException e) {
			log.warn("늦은 채점 저장 실패: sessionId={}, turn={}, message={}", sessionId, turnNumber, e.getMessage());
		}
	}

	/** 민원인 연기. 출력 검사 재시도 실패 → 세션 종료(시스템 오류), 추론 서비스 장애 → 503(턴 미소모). */
	private ComplainantReply act(TrainingSession session, ScenarioCard card, Intensity intensity, SceneFlow flow,
			List<PastTurn> history, int currentScene, String transcript, int turnNumber) {
		try {
			return complainantActor.reply(card, intensity, flow, history, currentScene, transcript,
					session.getActingSeed(), turnNumber);
		} catch (OutputRejectedException e) {
			endWithSystemError(session.getId());
			throw new BusinessException(ErrorCode.SESSION_ENDED_BY_SYSTEM_ERROR);
		} catch (InferenceServiceException e) {
			log.warn("민원인 연기 호출 실패: sessionId={}, message={}", session.getId(), e.getMessage());
			throw new BusinessException(ErrorCode.TRAINING_ENVIRONMENT_NOT_READY);
		}
	}

	/** 세션을 시스템 오류로 끝낸다 — 진행 중 자리도 함께 비운다. */
	private void endWithSystemError(Long sessionId) {
		transactionTemplate.executeWithoutResult(status -> trainingSessionRepository.findByIdForUpdate(sessionId)
				.filter(TrainingSession::isInProgress)
				.ifPresent(locked -> {
					locked.endWithSystemError(now());
					log.warn("훈련 세션 시스템 오류 종료: sessionId={}", sessionId);
				}));
	}

	/** 음성 서비스 전사 실패를 사용자에게 보일 오류 코드로 바꾼다. */
	private String transcribe(byte[] audio, String contentType, String hotwords) {
		try {
			return voiceClient.transcribe(audio, contentType, hotwords);
		} catch (VoiceServiceException e) {
			log.warn("전사 실패: kind={}, message={}", e.getKind(), e.getMessage());
			throw new BusinessException(switch (e.getKind()) {
				case AUDIO_UNREADABLE -> ErrorCode.AUDIO_UNREADABLE;
				case AUDIO_TOO_LARGE -> ErrorCode.AUDIO_TOO_LARGE;
				case UNAVAILABLE -> ErrorCode.TRAINING_ENVIRONMENT_NOT_READY;
			});
		}
	}

	/** 합성 실패는 환경 문제 — 턴을 소모하지 않고 503 */
	private byte[] synthesize(String line, VoiceStyle style) {
		try {
			return voiceClient.synthesize(line, style);
		} catch (VoiceServiceException e) {
			log.warn("합성 실패: message={}", e.getMessage());
			throw new BusinessException(ErrorCode.TRAINING_ENVIRONMENT_NOT_READY);
		}
	}

	private static Intensity toIntensity(int level) {
		return Intensity.fromLevel(level).orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REQUEST));
	}

	/** 현재 시각(초 단위) — DB TIMESTAMP 정밀도와 맞춰 응답과 저장값이 같게 한다 */
	private LocalDateTime now() {
		return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
	}

	private static long millis(long fromNanos, long toNanos) {
		return (toNanos - fromNanos) / 1_000_000;
	}
}
