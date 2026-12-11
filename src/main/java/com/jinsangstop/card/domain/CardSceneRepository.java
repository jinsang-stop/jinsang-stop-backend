package com.jinsangstop.card.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 장면 저장소. 읽기만 한다. */
public interface CardSceneRepository extends JpaRepository<CardScene, Long> {

	List<CardScene> findAllByCardIdOrderBySceneOrderAsc(Long cardId);
}
