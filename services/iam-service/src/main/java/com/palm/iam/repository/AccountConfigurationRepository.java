package com.palm.iam.repository;

import com.palm.iam.entity.AccountConfigurationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountConfigurationRepository extends JpaRepository<AccountConfigurationEntity, Long> {
}
