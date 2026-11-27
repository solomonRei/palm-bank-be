package com.palm.portfolio.ledger;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TransactionRepository extends JpaRepository<PortfolioTransactionEntity, Long> {

    Optional<PortfolioTransactionEntity> findByOrderRef(String orderRef);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PortfolioTransactionEntity t where t.id = :id")
    Optional<PortfolioTransactionEntity> findForUpdate(@Param("id") Long id);

    @Query("select t.id from PortfolioTransactionEntity t where t.status = :status "
            + "and t.expectedSettlementAt <= :now order by t.expectedSettlementAt, t.id")
    List<Long> findDue(@Param("status") TransactionStatus status, @Param("now") Instant now);

    /** PENDING journals whose settlement time has come, oldest first. */
    @Query("select t.id from PortfolioTransactionEntity t where t.status = com.palm.portfolio.ledger.TransactionStatus.PENDING "
            + "and t.orderType in (com.palm.portfolio.ledger.OrderType.JOURNAL_CASH, com.palm.portfolio.ledger.OrderType.JOURNAL_SECURITIES) "
            + "and t.expectedSettlementAt <= :now order by t.expectedSettlementAt, t.id")
    List<Long> findDueJournals(@Param("now") Instant now);

    List<PortfolioTransactionEntity> findByOrderIdAndStatus(Long orderId, TransactionStatus status);

    @Query("select t from PortfolioTransactionEntity t "
            + "where (:accountId is null or t.fromAccountId = :accountId or t.toAccountId = :accountId) "
            + "and (:status is null or t.status = :status) order by t.id desc")
    List<PortfolioTransactionEntity> search(@Param("accountId") Long accountId,
                                            @Param("status") TransactionStatus status);

    List<PortfolioTransactionEntity> findByToAccountIdAndOrderTypeAndStatusIn(Long accountId, OrderType type,
                                                                             Collection<TransactionStatus> statuses);

    List<PortfolioTransactionEntity> findByFromAccountIdAndOrderTypeAndStatusIn(Long accountId, OrderType type,
                                                                               Collection<TransactionStatus> statuses);
}
