package com.investlab.trading.repository;

import com.investlab.market.domain.record.Market;
import com.investlab.trading.domain.AccountResets;
import com.investlab.trading.domain.Accounts;
import com.investlab.trading.domain.CashEvents;
import com.investlab.trading.domain.Executions;
import com.investlab.trading.domain.Holdings;
import com.investlab.trading.domain.Orders;
import com.investlab.trading.domain.PerformancePeriods;
import com.investlab.trading.domain.record.CashEventKind;
import com.investlab.trading.domain.record.OrderSide;
import com.investlab.trading.domain.record.OrderStatus;
import com.investlab.trading.domain.record.OrderType;
import com.investlab.trading.domain.record.PeriodStartReason;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.datasource.url=jdbc:h2:mem:trading_repository;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=INTERVAL")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("local")
@ContextConfiguration(classes = TradingRepositoryTests.JpaConfig.class)
class TradingRepositoryTests {
    @Configuration(proxyBeanMethods = false)
    @EntityScan(basePackageClasses = Accounts.class)
    @EnableJpaRepositories(basePackageClasses = AccountsRepository.class)
    static class JpaConfig {}

    @Autowired AccountsRepository accounts;
    @Autowired PerformancePeriodsRepository periods;
    @Autowired OrdersRepository orders;
    @Autowired ExecutionsRepository executions;
    @Autowired HoldingsRepository holdings;
    @Autowired CashEventsRepository cashEvents;
    @Autowired AccountResetsRepository resets;
    @Autowired EntityManager entityManager;

    UUID userId;
    UUID instrumentId;
    Accounts account;
    PerformancePeriods period;

    /** 계좌와 첫 성과구간은 서로를 가리키므로 ID를 먼저 정하고 함께 저장한다. */
    @BeforeEach void openAccount() {
        userId = UUID.randomUUID();
        instrumentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        UUID periodId = UUID.randomUUID();
        account = accounts.save(Accounts.builder()
            .id(accountId).userId(userId).name("주식 계좌").market(Market.KR_STOCK).currentPeriodId(periodId).build());
        period = periods.save(PerformancePeriods.builder()
            .id(periodId).accountId(accountId).startReason(PeriodStartReason.OPEN).build());
        cashEvents.save(CashEvents.builder()
            .accountId(accountId).periodId(periodId).kind(CashEventKind.OPEN)
            .amount(Accounts.INITIAL_CAPITAL).balanceAfter(Accounts.INITIAL_CAPITAL).build());
        entityManager.flush();
        entityManager.clear();
    }

    @Test void savesAccountWithInitialCapitalAndFindsOpenPeriod() {
        var reloaded = accounts.findByIdAndUserId(account.getId(), userId).orElseThrow();
        assertThat(reloaded.getCashBalance()).isEqualByComparingTo("10000000");
        assertThat(reloaded.getReservedCash()).isEqualByComparingTo("0");
        assertThat(reloaded.getVersion()).isNotNull();
        assertThat(reloaded.getCreatedAt()).isNotNull();
        assertThat(accounts.findByIdAndUserId(account.getId(), UUID.randomUUID())).isEmpty();

        var open = periods.findByAccountIdAndEndedAtIsNull(account.getId()).orElseThrow();
        assertThat(open.getId()).isEqualTo(reloaded.getCurrentPeriodId());
        assertThat(open.getStartReason()).isEqualTo(PeriodStartReason.OPEN);
        assertThat(open.getRealizedPnl()).isEqualByComparingTo("0");
    }

    @Test void closedPeriodIsNotReturnedAsOpen() {
        var stored = periods.findById(period.getId()).orElseThrow();
        stored.end(Instant.now());
        entityManager.flush();
        entityManager.clear();
        assertThat(periods.findByAccountIdAndEndedAtIsNull(account.getId())).isEmpty();
    }

    @Test void lockQueriesUsePessimisticWrite() {
        var locked = accounts.findByIdForUpdate(account.getId()).orElseThrow();
        assertThat(entityManager.getLockMode(locked)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);

        var order = orders.saveAndFlush(buyOrder());
        entityManager.clear();
        var lockedOrder = orders.findByIdForUpdate(order.getId()).orElseThrow();
        assertThat(entityManager.getLockMode(lockedOrder)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }

    @Test void findsOnlyPendingOrdersByInstrumentAndAccount() {
        var pending = orders.save(buyOrder());
        var canceled = orders.save(buyOrder());
        canceled.cancel("USER");
        orders.save(otherInstrumentOrder());
        entityManager.flush();
        entityManager.clear();

        assertThat(orders.findByInstrumentIdAndStatus(instrumentId, OrderStatus.PENDING))
            .extracting(Orders::getId).containsExactly(pending.getId());
        assertThat(orders.findByAccountIdAndStatus(account.getId(), OrderStatus.PENDING)).hasSize(2);
        assertThat(orders.findByIdAndAccountId(pending.getId(), account.getId())).isPresent();
        assertThat(orders.findByIdAndAccountId(pending.getId(), UUID.randomUUID())).isEmpty();
        assertThat(orders.findByAccountId(account.getId(),
            PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt", "id"))).getTotalElements()).isEqualTo(3);
    }

    @Test void findsExpiredPendingOrders() {
        var now = Instant.now();
        var expired = orders.save(Orders.builder()
            .accountId(account.getId()).periodId(period.getId()).instrumentId(instrumentId)
            .side(OrderSide.BUY).type(OrderType.LIMIT).quantity(new BigDecimal("1"))
            .limitPrice(new BigDecimal("70000")).referencePrice(new BigDecimal("70000"))
            .reservedCash(new BigDecimal("70010.5")).feeRate(new BigDecimal("0.00015")).taxRate(BigDecimal.ZERO)
            .expiresAt(now.minus(1, ChronoUnit.MINUTES)).build());
        orders.save(buyOrder()); // expires_at 없음 (만료 대상 아님)
        entityManager.flush();
        entityManager.clear();

        assertThat(orders.findByStatusAndExpiresAtLessThanEqual(OrderStatus.PENDING, now))
            .extracting(Orders::getId).containsExactly(expired.getId());
    }

    @Test void findsExecutionsByOrderPeriodAndDateRange() {
        var order = orders.save(buyOrder());
        var executedAt = Instant.parse("2026-11-20T01:00:00Z");
        executions.save(Executions.builder()
            .orderId(order.getId()).accountId(account.getId()).periodId(period.getId())
            .instrumentId(instrumentId).side(OrderSide.BUY)
            .price(new BigDecimal("70000")).quantity(new BigDecimal("1")).grossAmount(new BigDecimal("70000"))
            .fee(new BigDecimal("10.5")).executedAt(executedAt).quoteAsOf(executedAt).build());
        entityManager.flush();
        entityManager.clear();

        assertThat(executions.findByOrderId(order.getId())).isPresent();
        assertThat(executions.existsByPeriodId(period.getId())).isTrue();
        assertThat(executions.existsByPeriodId(UUID.randomUUID())).isFalse();

        var page = PageRequest.of(0, 10);
        var from = Instant.parse("2026-11-20T00:00:00Z");
        var to = Instant.parse("2026-11-21T00:00:00Z");
        assertThat(executions.findByAccountIdAndExecutedAtGreaterThanEqualAndExecutedAtLessThan(
            account.getId(), from, to, page).getTotalElements()).isEqualTo(1);
        assertThat(executions.findByAccountIdAndExecutedAtGreaterThanEqualAndExecutedAtLessThan(
            account.getId(), to, to.plus(1, ChronoUnit.DAYS), page).getTotalElements()).isZero();
        assertThat(executions.findByAccountIdAndInstrumentIdAndExecutedAtGreaterThanEqualAndExecutedAtLessThan(
            account.getId(), UUID.randomUUID(), from, to, page).getTotalElements()).isZero();
    }

    @Test void findsLocksAndClearsHoldingsOfPeriod() {
        holdings.save(holding(instrumentId));
        holdings.save(holding(UUID.randomUUID()));
        entityManager.flush();
        entityManager.clear();

        assertThat(holdings.findByPeriodId(period.getId())).hasSize(2);
        var locked = holdings.findByPeriodIdAndInstrumentIdForUpdate(period.getId(), instrumentId).orElseThrow();
        assertThat(entityManager.getLockMode(locked)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);

        assertThat(holdings.deleteAllByPeriodId(period.getId())).isEqualTo(2);
        assertThat(holdings.findByPeriodIdAndInstrumentId(period.getId(), instrumentId)).isEmpty();
    }

    @Test void sumsCashLedgerAmounts() {
        assertThat(cashEvents.sumAmountByAccountId(account.getId())).isEqualByComparingTo("10000000");
        assertThat(cashEvents.sumAmountByAccountId(UUID.randomUUID())).isEqualByComparingTo("0");
        assertThat(cashEvents.findByAccountIdOrderByOccurredAtAsc(account.getId()))
            .extracting(CashEvents::getKind).containsExactly(CashEventKind.OPEN);
    }

    @Test void detectsResetOnSameKstDate() {
        var today = LocalDate.of(2026, 11, 29);
        resets.save(AccountResets.builder()
            .accountId(account.getId()).oldPeriodId(period.getId()).newPeriodId(UUID.randomUUID())
            .resetDateKst(today).cashBefore(new BigDecimal("9500000")).build());
        entityManager.flush();

        assertThat(resets.existsByAccountIdAndResetDateKst(account.getId(), today)).isTrue();
        assertThat(resets.existsByAccountIdAndResetDateKst(account.getId(), today.plusDays(1))).isFalse();
    }

    private Orders buyOrder() {
        return Orders.builder()
            .accountId(account.getId()).periodId(period.getId()).instrumentId(instrumentId)
            .side(OrderSide.BUY).type(OrderType.MARKET).quantity(new BigDecimal("1"))
            .referencePrice(new BigDecimal("70000")).reservedCash(new BigDecimal("73511.03"))
            .feeRate(new BigDecimal("0.00015")).taxRate(BigDecimal.ZERO).build();
    }

    private Orders otherInstrumentOrder() {
        return Orders.builder()
            .accountId(account.getId()).periodId(period.getId()).instrumentId(UUID.randomUUID())
            .side(OrderSide.BUY).type(OrderType.MARKET).quantity(new BigDecimal("1"))
            .referencePrice(new BigDecimal("50000")).reservedCash(new BigDecimal("52507.88"))
            .feeRate(new BigDecimal("0.00015")).taxRate(BigDecimal.ZERO).build();
    }

    private Holdings holding(UUID instrument) {
        return Holdings.builder()
            .accountId(account.getId()).periodId(period.getId()).instrumentId(instrument)
            .quantity(new BigDecimal("3")).costBasis(new BigDecimal("210031.5"))
            .averagePrice(new BigDecimal("70010.5")).build();
    }
}
