package com.palm.eligibility.persistence;

import com.palm.domain.order.OrderStatus;
import com.palm.domain.order.OrderType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    /** Statuses in which an order counts towards limits: it moves or has moved money. */
    List<OrderStatus> COUNTING = List.of(OrderStatus.QUEUED, OrderStatus.PROCESSING, OrderStatus.COMPLETED);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrderEntity o where o.id = :id")
    Optional<OrderEntity> findForUpdate(@Param("id") Long id);

    @Query("""
            select o from OrderEntity o
            where (:accountId is null or o.fromAccountId = :accountId or o.toAccountId = :accountId)
              and (:status is null or o.status = :status)
              and (:type is null or o.orderType = :type)
            order by o.id desc""")
    List<OrderEntity> search(@Param("accountId") Long accountId, @Param("status") OrderStatus status,
                             @Param("type") OrderType type);

    // ---------------------------------------------------------------- journals

    @Query("""
            select coalesce(sum(o.quantity), 0) from OrderEntity o
            where o.fromAccountId = :accountId and o.assetCode = :asset
              and o.orderType in (com.palm.domain.order.OrderType.JOURNAL_CASH, com.palm.domain.order.OrderType.JOURNAL_SECURITIES)
              and o.status in :statuses and coalesce(o.submittedAt, o.executedAt) >= :since""")
    BigDecimal sumJournalOutgoingSince(@Param("accountId") Long accountId, @Param("asset") String asset,
                                       @Param("since") Instant since, @Param("statuses") Collection<OrderStatus> statuses);

    /** IRA contributions of a person: journals into an IRA and ACH deposits into an IRA alike. */
    @Query("""
            select coalesce(sum(o.quantity), 0) from OrderEntity o
            where o.beneficiaryPartyId = :partyId and o.category = 'IRA_CONTRIBUTION'
              and o.status in :statuses and coalesce(o.submittedAt, o.executedAt) >= :since""")
    BigDecimal sumIraContributionsSince(@Param("partyId") Long partyId, @Param("since") Instant since,
                                        @Param("statuses") Collection<OrderStatus> statuses);

    @Query("""
            select o.id from OrderEntity o
            where o.fromAccountId = :fromId and o.toAccountId = :toId and o.assetCode = :asset
              and o.quantity = :quantity and o.status in :statuses
              and coalesce(o.submittedAt, o.executedAt) >= :since
              and (:excludeId is null or o.id <> :excludeId)
            order by o.id desc""")
    List<Long> findJournalDuplicates(@Param("fromId") Long fromId, @Param("toId") Long toId,
                                     @Param("asset") String asset, @Param("quantity") BigDecimal quantity,
                                     @Param("since") Instant since, @Param("excludeId") Long excludeId,
                                     @Param("statuses") Collection<OrderStatus> statuses);

    // ---------------------------------------------------------------- ACH

    @Query("""
            select coalesce(sum(o.quantity), 0) from OrderEntity o
            where o.orderType = :type and (o.fromAccountId = :accountId or o.toAccountId = :accountId)
              and o.status in :statuses and o.submittedAt >= :since""")
    BigDecimal sumAchSince(@Param("accountId") Long accountId, @Param("type") OrderType type,
                           @Param("since") Instant since, @Param("statuses") Collection<OrderStatus> statuses);

    /** Orders of the account that the bank returned (reason code R..). */
    @Query("""
            select o from OrderEntity o
            where o.orderType in (com.palm.domain.order.OrderType.ACH_DEPOSIT, com.palm.domain.order.OrderType.ACH_WITHDRAWAL)
              and (o.fromAccountId = :accountId or o.toAccountId = :accountId)
              and o.transactionStatus = 'RETURNED' and o.updatedAt >= :since
            order by o.updatedAt desc""")
    List<OrderEntity> findAchReturnsSince(@Param("accountId") Long accountId, @Param("since") Instant since);

    @Query("""
            select o.id from OrderEntity o
            where o.orderType = :type and (o.fromAccountId = :accountId or o.toAccountId = :accountId)
              and o.bankRelationshipId = :bankId and o.quantity = :amount
              and o.status in :statuses and o.submittedAt >= :since
              and (:excludeId is null or o.id <> :excludeId)
            order by o.id desc""")
    List<Long> findAchDuplicates(@Param("accountId") Long accountId, @Param("type") OrderType type,
                                 @Param("bankId") Long bankId, @Param("amount") BigDecimal amount,
                                 @Param("since") Instant since, @Param("excludeId") Long excludeId,
                                 @Param("statuses") Collection<OrderStatus> statuses);
}
