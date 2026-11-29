package com.investlab.trading.repository;

import com.investlab.trading.domain.Executions;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ExecutionsRepository extends JpaRepository<Executions, UUID> {

    /** 주문당 체결은 최대 1건 */
    Optional<Executions> findByOrderId(UUID orderId);

    /** 체결 이력: 기간 필터 (from 이상, to 미만) */
    Page<Executions> findByAccountIdAndExecutedAtGreaterThanEqualAndExecutedAtLessThan(
            UUID accountId, Instant from, Instant to, Pageable pageable);

    /** 체결 이력: 기간 + 종목 필터 */
    Page<Executions> findByAccountIdAndInstrumentIdAndExecutedAtGreaterThanEqualAndExecutedAtLessThan(
            UUID accountId, UUID instrumentId, Instant from, Instant to, Pageable pageable);

    /** 랭킹 참여 조건: 현재 구간에 체결이 1건 이상 있는지 */
    boolean existsByPeriodId(UUID periodId);
}
