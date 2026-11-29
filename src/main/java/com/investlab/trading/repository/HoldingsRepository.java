package com.investlab.trading.repository;

import com.investlab.trading.domain.Holdings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HoldingsRepository extends JpaRepository<Holdings, UUID> {

    /** 잔고 조회: 현재 구간의 보유종목 */
    List<Holdings> findByPeriodId(UUID periodId);

    Optional<Holdings> findByPeriodIdAndInstrumentId(UUID periodId, UUID instrumentId);

    /** 매도 예약 · 체결에서 보유 행을 잠근다. 계좌 → 주문 다음에 호출한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Holdings h where h.periodId = :periodId and h.instrumentId = :instrumentId")
    Optional<Holdings> findByPeriodIdAndInstrumentIdForUpdate(
            @Param("periodId") UUID periodId, @Param("instrumentId") UUID instrumentId);

    /** 자금 초기화: 구간의 보유종목을 모두 삭제하고 삭제 건수(holdings_cleared)를 돌려준다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Holdings h where h.periodId = :periodId")
    int deleteAllByPeriodId(@Param("periodId") UUID periodId);
}
