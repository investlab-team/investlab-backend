package com.investlab.trading.repository;

import com.investlab.trading.domain.PerformancePeriods;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PerformancePeriodsRepository extends JpaRepository<PerformancePeriods, UUID> {

    /** 계좌의 현재 열린 성과구간 (ended_at IS NULL, 계좌당 1개) */
    Optional<PerformancePeriods> findByAccountIdAndEndedAtIsNull(UUID accountId);

    Optional<PerformancePeriods> findByIdAndAccountId(UUID id, UUID accountId);
}
