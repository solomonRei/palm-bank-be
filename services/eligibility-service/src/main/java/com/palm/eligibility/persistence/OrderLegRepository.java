package com.palm.eligibility.persistence;

import com.palm.domain.order.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface OrderLegRepository extends JpaRepository<OrderLegEntity, Long> {

    List<OrderLegEntity> findByOrderIdOrderByLegNoAsc(Long orderId);

    List<OrderLegEntity> findByOrderIdInOrderByOrderIdAscLegNoAsc(Collection<Long> orderIds);

    /**
     * Outgoing journal quantity of the asset carried by the 2nd, 3rd... legs of multi-asset orders. The first
     * leg is mirrored on the order row and already counted by {@link OrderRepository#sumJournalOutgoingSince}.
     */
    @Query("""
            select coalesce(sum(l.quantity), 0) from OrderLegEntity l, OrderEntity o
            where l.orderId = o.id and l.legNo > 1
              and o.fromAccountId = :accountId and l.assetCode = :asset
              and o.orderType in (com.palm.domain.order.OrderType.JOURNAL_CASH, com.palm.domain.order.OrderType.JOURNAL_SECURITIES)
              and o.status in :statuses and coalesce(o.submittedAt, o.executedAt) >= :since""")
    BigDecimal sumExtraJournalLegsSince(@Param("accountId") Long accountId, @Param("asset") String asset,
                                        @Param("since") Instant since,
                                        @Param("statuses") Collection<OrderStatus> statuses);
}
