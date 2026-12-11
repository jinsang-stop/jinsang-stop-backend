-- 캐릭터 목소리 — 카드마다 민원인 기본 음높이(반음). 합성 음성 서비스의 화자가 하나뿐이라
-- 음높이로 캐릭터를 나눈다(예: 40대 남성은 낮게). 감정에 따른 변화는 그 위에 더한다.
ALTER TABLE scenario_card ADD COLUMN voice_pitch DOUBLE NOT NULL DEFAULT 0;

UPDATE scenario_card SET voice_pitch = -4.0 WHERE name = '영수증 없는 도시락 환불';
UPDATE scenario_card SET voice_pitch = 0.5 WHERE name = '주문 실수 음료 재제조와 보상 요구';
