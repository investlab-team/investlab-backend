package com.investlab.trading.repository;

import com.investlab.trading.domain.Accounts;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AccountsRepository extends JpaRepository<Accounts, UUID> {

    /** 소유권 확인용: 본인 계좌만 조회 */
    Optional<Accounts> findByIdAndUserId(UUID id, UUID userId);

    /**
     * 주문 접수 · 체결 · 취소 · 초기화에서 계좌 행을 잠근다 (SELECT ... FOR UPDATE).
     * 잠금 순서: 계좌 → 주문 → 보유종목.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Accounts a where a.id = :id")
    Optional<Accounts> findByIdForUpdate(@Param("id") UUID id);
}
