-- 장면 — 카드 하나를 몇 개의 장면으로 나누고, 직원 응대가 장면의 통과 조건을 넘으면 다음 장면으로 간다(게임형 프로토타입).
-- 장면도 카드처럼 사람이 쓴다(ADR-0003). 마지막 장면의 통과 조건이 곧 카드의 진정 조건이다.
CREATE TABLE card_scene (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    card_id              BIGINT       NOT NULL,
    scene_order          INT          NOT NULL,
    title                VARCHAR(40)  NOT NULL,
    complainant_behavior TEXT         NOT NULL,
    pass_condition       TEXT         NOT NULL,
    -- 이 장면에서 손님의 기본 표정(annoyed·angry 등) — 화면 캐릭터 이미지 선택에 쓴다
    mood                 VARCHAR(20)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_card_scene_order UNIQUE (card_id, scene_order),
    CONSTRAINT fk_card_scene_card FOREIGN KEY (card_id) REFERENCES scenario_card (id)
);

-- 첫 마디 — 세션을 시작하면 손님이 먼저 건네는 말
ALTER TABLE scenario_card ADD COLUMN opening_line TEXT NULL;

-- 지금 진행 중인 장면(1부터)
ALTER TABLE training_session ADD COLUMN current_scene INT NOT NULL DEFAULT 1;

-- 턴마다: 그 턴이 속한 장면, 연기 호출의 장면 판정과 근거, 채점의 한 줄 조언
ALTER TABLE utterance_turn ADD COLUMN scene_order INT NULL;
ALTER TABLE utterance_turn ADD COLUMN judgement VARCHAR(20) NULL;
ALTER TABLE utterance_turn ADD COLUMN judgement_reason VARCHAR(200) NULL;
ALTER TABLE utterance_turn ADD COLUMN advice VARCHAR(200) NULL;

UPDATE scenario_card
SET opening_line = '저기요! 어제 여기서 산 도시락인데 열어 보니까 상했잖아요. 이거 어떻게 할 거예요?'
WHERE name = '영수증 없는 도시락 환불';

UPDATE scenario_card
SET opening_line = '저기요, 이거 제가 시킨 거 아니잖아요. 점심시간 얼마 없는데 지금 장난해요?'
WHERE name = '주문 실수 음료 재제조와 보상 요구';

INSERT INTO card_scene (card_id, scene_order, title, complainant_behavior, pass_condition, mood)
SELECT id, 1, '불만 터뜨리기',
       '상한 도시락을 계산대에 올려놓고 불쾌감을 쏟아낸다. 이 매장 단골이라는 점을 강조한다.',
       '직원이 상한 음식 때문에 손님이 겪은 불편과 불쾌함을 먼저 말로 인정하고 사과한다.',
       'annoyed'
FROM scenario_card WHERE name = '영수증 없는 도시락 환불';

INSERT INTO card_scene (card_id, scene_order, title, complainant_behavior, pass_condition, mood)
SELECT id, 2, '현금 환불 고집',
       '영수증은 없지만 지금 당장 현금으로 전액 환불해 달라고 재촉한다. 출근이 급하다며 언성을 높인다.',
       '직원이 구매 내역 확인 없이는 현금 환불을 해 줄 수 없다는 점을 얼버무리지 않고 차분하게 설명한다.',
       'angry'
FROM scenario_card WHERE name = '영수증 없는 도시락 환불';

INSERT INTO card_scene (card_id, scene_order, title, complainant_behavior, pass_condition, mood)
SELECT id, 3, '대안 받아들이기',
       '결제 수단이 기억나지 않는다며 확인 절차를 귀찮아하고, 그냥 해 주면 되지 않느냐고 버틴다.',
       '직원이 상한 음식 때문에 불편했던 점을 인정하면서, 카드 결제 내역 조회나 본사 고객센터 접수 같은 확인 가능한 대안을 분명하게 제시한다.',
       'annoyed'
FROM scenario_card WHERE name = '영수증 없는 도시락 환불';

INSERT INTO card_scene (card_id, scene_order, title, complainant_behavior, pass_condition, mood)
SELECT id, 1, '주문 실수 항의',
       '주문과 다른 음료를 내밀며 짜증을 낸다. 줄이 길어 이미 오래 기다렸다고 불평한다.',
       '직원이 음료가 잘못 나와 기다리게 한 불편을 먼저 인정하고 사과한다. 사과만 반복하지 않는다.',
       'annoyed'
FROM scenario_card WHERE name = '주문 실수 음료 재제조와 보상 요구';

INSERT INTO card_scene (card_id, scene_order, title, complainant_behavior, pass_condition, mood)
SELECT id, 2, '쿠폰 요구',
       '다음에 쓸 무료 음료 쿠폰까지 달라고 요구하며, 안 주면 리뷰를 쓰겠다고 압박한다.',
       '직원이 규정에 없는 무료 음료 쿠폰은 드릴 수 없다는 점을 얼버무리지 않고 차분하고 분명하게 안내한다.',
       'angry'
FROM scenario_card WHERE name = '주문 실수 음료 재제조와 보상 요구';

INSERT INTO card_scene (card_id, scene_order, title, complainant_behavior, pass_condition, mood)
SELECT id, 3, '빠른 재제조 확인',
       '그럼 적어도 지금 당장 제대로 만들어 달라며 시간을 재촉한다.',
       '직원이 기다리게 한 불편을 인정하고, 음료를 우선 다시 만들어 주겠다고 약속하면서 쿠폰은 드릴 수 없다는 점을 차분하고 분명하게 안내한다.',
       'annoyed'
FROM scenario_card WHERE name = '주문 실수 음료 재제조와 보상 요구';
