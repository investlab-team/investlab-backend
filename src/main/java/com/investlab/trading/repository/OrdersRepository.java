package com.investlab.trading.repository;

import com.investlab.trading.domain.Orders;
import com.investlab.trading.domain.record.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrdersRepository extends JpaRepository<Orders, UUID> {

    /** 계좌 소속 확인용 */
    Optional<Orders> findByIdAndAccountId(UUID id, UUID accountId);

    /** 주문 이력 조회 (정렬은 Pageable로 지정, 예: createdAt DESC, id DESC) */
    Page<Orders> findByAccountId(UUID accountId, Pageable pageable);

    /** 미체결 조회 · 초기화 시 일괄 취소 대상 */
    List<Orders> findByAccountIdAndStatus(UUID accountId, OrderStatus status);

    /** 1분 체결 배치: 종목별 PENDING 주문 */
    List<Orders> findByInstrumentIdAndStatus(UUID instrumentId, OrderStatus status);

    /** 장 마감 처리: 만료 시각이 지난 주문 */
    List<Orders> findByStatusAndExpiresAtLessThanEqual(OrderStatus status, Instant now);

    /** 체결 · 취소에서 주문 행을 잠근다. 반드시 계좌를 먼저 잠근 뒤 호출한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Orders o where o.id = :id")
    Optional<Orders> findByIdForUpdate(@Param("id") UUID id);
}
