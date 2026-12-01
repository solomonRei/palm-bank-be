package com.palm.eligibility.persistence;

import com.palm.domain.policy.PolicyScope;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PolicySettingRepository extends JpaRepository<PolicySettingEntity, Long> {

    List<PolicySettingEntity> findByPolicyKey(String policyKey);

    Optional<PolicySettingEntity> findByPolicyKeyAndScopeAndScopeValue(String policyKey, PolicyScope scope, String scopeValue);

    List<PolicySettingEntity> findAllByOrderByPolicyKeyAscScopeAsc();
}
