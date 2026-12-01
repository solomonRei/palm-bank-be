package com.palm.eligibility.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DocumentOverrideRepository extends JpaRepository<DocumentOverrideEntity, Long> {

    List<DocumentOverrideEntity> findByOrderIdAndRevokedAtIsNullOrderByIdAsc(Long orderId);
}
