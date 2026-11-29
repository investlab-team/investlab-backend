package com.investlab.trading.repository;

import com.investlab.trading.domain.CashEvents;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface CashEventsRepository extends JpaRepository<CashEvents, UUID> {

    List<CashEvents> findByAccountIdOrderByOccurredAtAsc(UUID accountId);

    /** 검증용: 계좌의 전체 원장 amount 합 = accounts.cash_balance */
    @Query("select coalesce(sum(c.amount), 0) from CashEvents c where c.accountId = :accountId")
    BigDecimal sumAmountByAccountId(@Param("accountId") UUID accountId);
}
