package com.chinbiz.api.alimtalk;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** 알림톡·문자 발송 이력 (Insert-Only) */
public interface AlimtalkLogRepository extends JpaRepository<AlimtalkLog, Long> {
    Page<AlimtalkLog> findAllByOrderByIdDesc(Pageable p);

    /** 이력 필터 (발송수단·템플릿·결과 — null 이면 전체) */
    @Query("select l from AlimtalkLog l where (:channel is null or l.channel = :channel) " +
            "and (:code is null or l.eventCode = :code) and (:result is null or l.result = :result) order by l.id desc")
    Page<AlimtalkLog> search(@Param("channel") String channel, @Param("code") String code,
                             @Param("result") String result, Pageable p);

    /** 발송 현황 집계 — [channel, result, count] */
    @Query("select l.channel, l.result, count(l) from AlimtalkLog l where l.createdAt >= :from group by l.channel, l.result")
    List<Object[]> stats(@Param("from") java.time.LocalDateTime from);

    /** 이벤트·참조ID(발송 회원)별 기간 내 발송 건수 — 추천 초대 일일 발송 제한 (docs/38) */
    long countByEventCodeAndRefIdAndCreatedAtGreaterThanEqual(String eventCode, Long refId, java.time.LocalDateTime from);
}
