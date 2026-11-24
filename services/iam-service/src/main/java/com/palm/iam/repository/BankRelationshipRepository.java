package com.palm.iam.repository;

import com.palm.iam.entity.BankRelationshipEntity;
import com.palm.iam.model.BankRelationshipStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface BankRelationshipRepository extends JpaRepository<BankRelationshipEntity, Long> {

    List<BankRelationshipEntity> findByAccountIdOrderByIdAsc(Long accountId);

    boolean existsByAccountIdAndStatusIn(Long accountId, Collection<BankRelationshipStatus> statuses);
}
