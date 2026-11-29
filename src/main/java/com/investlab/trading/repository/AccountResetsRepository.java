package com.investlab.trading.repository;

import com.investlab.trading.domain.AccountResets;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.UUID;

public interface AccountResetsRepository extends JpaRepository<AccountResets, UUID> {

    /** 계좌당 KST 하루 1회 초기화 검증 */
    boolean existsByAccountIdAndResetDateKst(UUID accountId, LocalDate resetDateKst);
}
