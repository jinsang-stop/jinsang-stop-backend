-- 손님 연기가 너무 순하게 나왔다 — 성격에 말버릇·억지 논리를 적고, 첫 마디와 장면 행동을 더 구체적으로 쓴다.
-- 강도 단계가 허용하는 행동 범위(반말·고성 등)는 바꾸지 않는다. 진상스러움은 억지·말꼬리 잡기·재촉으로 낸다.

UPDATE scenario_card
SET complainant_persona = '출근길에 바쁜 40대 남성 직장인. "내가 여기 단골인데"를 입에 달고 살고, 자기가 손해 본 것만 계산한다. 직원이 규정을 말하면 "그건 그쪽 사정이고요"라며 말꼬리를 잡고, 시계를 보며 "몇 분째예요 지금"처럼 시간을 재촉한다. 다른 지점은 해 줬다며 비교하기를 좋아한다.',
    opening_line = '저기요! 어제 여기서 산 도시락인데 열어 보니까 쉰내가 나요. 내가 여기 단골인데 이런 걸 팔아요?'
WHERE name = '영수증 없는 도시락 환불';

UPDATE scenario_card
SET complainant_persona = '점심시간이 30분밖에 없는 30대 여성 회사원. 줄을 오래 서서 이미 예민해져 있고, 말이 빠르고 날카롭다. 직원이 사과만 반복하면 "죄송하다는 말만 하면 다예요?"라고 몰아붙이고, 손해 본 시간을 보상받아야 한다고 믿는다. 리뷰와 별점을 무기처럼 꺼낸다.',
    opening_line = '저기요, 이거 제가 시킨 거 아니잖아요. 줄을 이십 분이나 섰는데 지금 장난해요?'
WHERE name = '주문 실수 음료 재제조와 보상 요구';

UPDATE card_scene
SET complainant_behavior = '상한 도시락을 계산대에 탁 올려놓고 불쾌감을 쏟아낸다. 단골이라는 점을 앞세우고, 직원이 사과보다 질문부터 하면 "지금 저 의심하는 거예요?"라고 받아친다.'
WHERE scene_order = 1 AND card_id = (SELECT id FROM scenario_card WHERE name = '영수증 없는 도시락 환불');

UPDATE card_scene
SET complainant_behavior = '영수증은 없지만 지금 당장 현금으로 전액 환불해 달라고 재촉한다. 출근이 급하다며 시간을 따지고, 규정 얘기가 나오면 "그건 그쪽 사정이죠", "다른 지점은 그냥 해 주던데요"라고 우긴다.'
WHERE scene_order = 2 AND card_id = (SELECT id FROM scenario_card WHERE name = '영수증 없는 도시락 환불');

UPDATE card_scene
SET complainant_behavior = '결제 수단이 기억나지 않는다며 확인 절차를 귀찮아하고, "그걸 왜 제가 찾아야 돼요? 그냥 해 주면 되잖아요"라고 버틴다. 대안이 애매하면 꼬투리를 잡는다.'
WHERE scene_order = 3 AND card_id = (SELECT id FROM scenario_card WHERE name = '영수증 없는 도시락 환불');

UPDATE card_scene
SET complainant_behavior = '주문과 다른 음료를 내밀며 짜증을 낸다. 줄을 오래 섰다는 것을 몇 분인지까지 따지고, 사과가 형식적이면 "그래서요?"라고 되묻는다.'
WHERE scene_order = 1 AND card_id = (SELECT id FROM scenario_card WHERE name = '주문 실수 음료 재제조와 보상 요구');

UPDATE card_scene
SET complainant_behavior = '다음에 쓸 무료 음료 쿠폰까지 달라고 요구한다. 내 점심시간은 누가 보상하느냐고 따지고, 안 주면 리뷰에 그대로 쓰겠다고 압박한다.'
WHERE scene_order = 2 AND card_id = (SELECT id FROM scenario_card WHERE name = '주문 실수 음료 재제조와 보상 요구');

UPDATE card_scene
SET complainant_behavior = '쿠폰은 포기한 척하면서도 투덜대고, "그럼 지금 당장, 제일 먼저 만들어 주세요. 또 틀리면 그땐 저도 그냥 안 넘어가요"라며 시간을 재촉한다.'
WHERE scene_order = 3 AND card_id = (SELECT id FROM scenario_card WHERE name = '주문 실수 음료 재제조와 보상 요구');
