-- 캐릭터 목소리 2 — 음높이만으로는 두 손님이 같은 사람처럼 들렸다(합성 화자가 하나뿐).
-- 음색(포먼트 비율)·기본 말 빠르기·억양 폭을 카드마다 둬서 체구·나이·성격이 다른 목소리로 나눈다.
-- 감정에 따른 변화는 그 위에 더한다(ComplainantMood).
ALTER TABLE scenario_card ADD COLUMN voice_formant DOUBLE NULL;
ALTER TABLE scenario_card ADD COLUMN voice_speed DOUBLE NOT NULL DEFAULT 1.0;
ALTER TABLE scenario_card ADD COLUMN voice_intonation DOUBLE NOT NULL DEFAULT 0.5;

-- 출근길 40대 남성 — 낮고 굵게, 말은 보통 빠르기에 억양은 조금 들쑥날쑥
UPDATE scenario_card
SET voice_pitch = -5.5, voice_formant = 0.84, voice_speed = 1.0, voice_intonation = 0.55
WHERE name = '영수증 없는 도시락 환불';

-- 점심시간에 쫓기는 30대 회사원 — 높고 가늘게, 빠르고 날카로운 억양
UPDATE scenario_card
SET voice_pitch = 1.0, voice_formant = 1.07, voice_speed = 1.08, voice_intonation = 0.65
WHERE name = '주문 실수 음료 재제조와 보상 요구';
