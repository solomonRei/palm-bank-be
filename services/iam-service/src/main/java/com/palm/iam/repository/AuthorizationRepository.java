package com.palm.iam.repository;

import com.palm.iam.entity.AuthorizationEntity;
import com.palm.iam.model.AuthorizationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AuthorizationRepository extends JpaRepository<AuthorizationEntity, Long> {

    List<AuthorizationEntity> findByAccountIdOrderById(Long accountId);

    @Query("""
            select a from AuthorizationEntity a
            where a.accountId = :accountId and a.status = :status
              and a.validFrom <= :at and (a.validUntil is null or a.validUntil > :at)
            order by a.id""")
    List<AuthorizationEntity> findValidAt(@Param("accountId") Long accountId,
                                          @Param("status") AuthorizationStatus status,
                                          @Param("at") Instant at);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AuthorizationEntity a where a.id = :id")
    Optional<AuthorizationEntity> findForUpdate(@Param("id") Long id);
}
