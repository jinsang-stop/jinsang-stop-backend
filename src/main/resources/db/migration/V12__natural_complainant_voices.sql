-- 민원인을 아저씨·아줌마처럼 들리게 하고 대사를 자연스럽게 다듬는다(backend#24).
-- 2026-12-17 시연에서 나온 문제:
--   1) 카드1(40대 남성) 목소리가 분노 때 평균 약 170~180Hz로 성인 남성 음역(대략 100~150Hz)보다 높았다
--   2) 장면 행동에 적힌 인용문("그걸 왜 제가 찾아야 돼요? ...")을 세션마다 토씨까지 그대로 읽었다
--   3) 전사기가 '환불'을 '한불', '영수증'을 '명수증'으로 적어 엉뚱하게 되물었다
-- 카드2는 32세 회사원에서 40대 후반 여성(아줌마)으로 바꾼다(사용자 결정, 초상 재생성은 frontend#23).

-- 전사 힌트 낱말 — 음성 서비스 /transcribe 의 hotwords 로 보낸다(voice#15). 200자 상한은 음성 서비스와 같다
ALTER TABLE scenario_card ADD COLUMN transcription_hints VARCHAR(200) NULL;

-- 목소리: 합성 원래 목소리 평균 약 206Hz 기준
--   카드1 -9반음 ≈ 122Hz(감정 -10 ~ -7반음 ≈ 116~137Hz), 음색 0.80으로 굵게, 살짝 느리고 억양은 덤덤하게
--   카드2 -1.5반음 ≈ 189Hz(중년 여성 음역), 음색 0.96으로 조금 두껍게, 빠르고 억양은 크게 출렁이게
UPDATE scenario_card
SET complainant_persona = '출근길에 바쁜 40대 중반 남성 직장인. 직원을 "이봐요"라고 부르고, "거참", "아니 근데" 같은 말을 붙여 툭툭 끊어 말한다. 자기가 이 가게 단골이라는 점을 자꾸 내세우고, 자기가 손해 본 것만 계산한다. 직원이 규정을 말하면 그건 가게 사정이라고 말꼬리를 잡고, 시계를 보며 시간이 없다고 재촉한다. 다른 지점은 해 줬다며 비교하기를 좋아한다.',
    voice_pitch = -9.0,
    voice_formant = 0.80,
    voice_speed = 0.97,
    voice_intonation = 0.5,
    transcription_hints = '영수증 환불 현금 카드 결제 내역 조회 본사 고객센터 도시락 단골 지점'
WHERE name = '영수증 없는 도시락 환불';

UPDATE scenario_card
SET complainant_persona = '근처에서 장사하다 점심 먹으러 잠깐 나온 40대 후반 여성. 시간이 빠듯해 줄을 오래 선 것에 이미 예민하다. 말이 빠르고 목소리가 크며, "아니 세상에", "내가 진짜" 같은 말로 시작해 혀를 차듯 말한다. 직원을 "학생"이라고 부르며 나이로 누르려 하고, 사과만 반복하면 사과만 하면 다냐고 몰아붙인다. 손해 본 시간을 보상받아야 한다고 믿고, 리뷰와 별점을 무기처럼 꺼낸다.',
    opening_line = '아니 학생, 이거 내가 시킨 거 아니잖아요. 줄을 이십 분이나 섰는데 세상에, 이걸 주면 어떡해요?',
    voice_pitch = -1.5,
    voice_formant = 0.96,
    voice_speed = 1.10,
    voice_intonation = 0.75,
    transcription_hints = '음료 주문 다시 만들어 쿠폰 규정 리뷰 별점 아메리카노 라떼 영수증 보상'
WHERE name = '주문 실수 음료 재제조와 보상 요구';

-- 장면 행동: 인용문을 묘사로 바꾼다. 모델이 따옴표 속 문장을 그대로 읽는 것을 막는다
UPDATE card_scene
SET complainant_behavior = '상한 도시락을 계산대에 탁 올려놓고 불쾌감을 쏟아낸다. 단골이라는 점을 앞세우고, 직원이 사과보다 질문부터 하면 자기를 의심하느냐며 기분 나빠한다.'
WHERE scene_order = 1 AND card_id = (SELECT id FROM scenario_card WHERE name = '영수증 없는 도시락 환불');

UPDATE card_scene
SET complainant_behavior = '영수증은 없지만 지금 당장 현금으로 전액 환불해 달라고 재촉한다. 출근이 급하다며 시간을 따지고, 규정 얘기가 나오면 그건 가게 사정이라고 넘기며 다른 지점은 그냥 해 줬다고 우긴다.'
WHERE scene_order = 2 AND card_id = (SELECT id FROM scenario_card WHERE name = '영수증 없는 도시락 환불');

UPDATE card_scene
SET complainant_behavior = '결제 수단이 기억나지 않는다며 확인 절차를 귀찮아하고, 그걸 왜 손님이 찾아야 하느냐고 버틴다. 대안이 애매하면 꼬투리를 잡는다.'
WHERE scene_order = 3 AND card_id = (SELECT id FROM scenario_card WHERE name = '영수증 없는 도시락 환불');

UPDATE card_scene
SET complainant_behavior = '주문과 다른 음료를 내밀며 짜증을 낸다. 줄을 몇 분이나 섰는지까지 따지고, 사과가 형식적이면 그래서 어쩌라는 거냐고 되묻는다.'
WHERE scene_order = 1 AND card_id = (SELECT id FROM scenario_card WHERE name = '주문 실수 음료 재제조와 보상 요구');

UPDATE card_scene
SET complainant_behavior = '다음에 쓸 무료 음료 쿠폰까지 달라고 요구한다. 버린 점심시간은 누가 보상하느냐고 따지고, 안 주면 리뷰에 그대로 쓰겠다고 압박한다.'
WHERE scene_order = 2 AND card_id = (SELECT id FROM scenario_card WHERE name = '주문 실수 음료 재제조와 보상 요구');

UPDATE card_scene
SET complainant_behavior = '쿠폰은 포기한 척하면서도 투덜대고, 지금 당장 제일 먼저 만들어 달라며 또 틀리면 그때는 가만있지 않겠다고 시간을 재촉한다.'
WHERE scene_order = 3 AND card_id = (SELECT id FROM scenario_card WHERE name = '주문 실수 음료 재제조와 보상 요구');
