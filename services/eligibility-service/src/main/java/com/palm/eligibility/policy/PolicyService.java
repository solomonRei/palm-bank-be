package com.palm.eligibility.policy;

import com.palm.domain.policy.Policies;
import com.palm.domain.policy.PolicyKey;
import com.palm.domain.policy.PolicyScope;
import com.palm.domain.port.AccountSnapshot;
import com.palm.eligibility.persistence.PolicySettingEntity;
import com.palm.eligibility.persistence.PolicySettingRepository;
import com.palm.eligibility.service.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Layered configuration over code: the effective value of a rule parameter is the most specific
 * override (ACCOUNT -> REGISTRATION_TYPE -> ACCOUNT_TYPE -> GLOBAL), else the code default in
 * {@link PolicyKey}. Rules never see where a value came from; operators can see it in
 * {@code GET /api/policies/effective}.
 */
@Service
@RequiredArgsConstructor
public class PolicyService implements Policies {

    public record Resolved(PolicyKey key, BigDecimal value, String source) {
    }

    private final PolicySettingRepository repository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public BigDecimal value(PolicyKey key, AccountSnapshot account) {
        return resolve(key, account).value();
    }

    @Transactional(readOnly = true)
    public Resolved resolve(PolicyKey key, AccountSnapshot account) {
        Map<String, PolicySettingEntity> overrides = repository.findByPolicyKey(key.key()).stream()
                .collect(Collectors.toMap(p -> p.getScope() + ":" + p.getScopeValue(), Function.identity()));
        for (PolicyScope scope : PolicyScope.values()) {
            Optional<String> scopeValue = scopeValue(scope, account);
            if (scopeValue.isPresent()) {
                PolicySettingEntity hit = overrides.get(scope + ":" + scopeValue.get());
                if (hit != null) {
                    return new Resolved(key, hit.getValue().stripTrailingZeros(), scope + "=" + scopeValue.get());
                }
            }
        }
        return new Resolved(key, key.codeDefault(account == null ? null : account.type()),
                account != null && key.codeDefaultsByAccountType().containsKey(account.type())
                        ? "CODE (ACCOUNT_TYPE=" + account.type() + ")" : "CODE");
    }

    @Transactional(readOnly = true)
    public List<Resolved> effective(AccountSnapshot account) {
        return Arrays.stream(PolicyKey.values()).map(k -> resolve(k, account)).toList();
    }

    @Transactional(readOnly = true)
    public List<PolicySettingEntity> overrides() {
        return repository.findAllByOrderByPolicyKeyAscScopeAsc();
    }

    @Transactional
    public PolicySettingEntity put(PolicyKey key, PolicyScope scope, String scopeValue, BigDecimal value, String updatedBy) {
        if (value.signum() < 0) {
            throw new ServiceException(400, "INVALID_POLICY_VALUE", "Policy values cannot be negative");
        }
        String normalized = normalize(scope, scopeValue);
        PolicySettingEntity e = repository.findByPolicyKeyAndScopeAndScopeValue(key.key(), scope, normalized)
                .orElseGet(PolicySettingEntity::new);
        e.setPolicyKey(key.key());
        e.setScope(scope);
        e.setScopeValue(normalized);
        e.setValue(value);
        e.setUpdatedBy(updatedBy);
        e.setUpdatedAt(clock.instant());
        return repository.save(e);
    }

    @Transactional
    public void delete(PolicyKey key, PolicyScope scope, String scopeValue) {
        PolicySettingEntity e = repository.findByPolicyKeyAndScopeAndScopeValue(key.key(), scope, normalize(scope, scopeValue))
                .orElseThrow(() -> new ServiceException(404, "POLICY_OVERRIDE_NOT_FOUND",
                        "No override of " + key.key() + " for " + scope + " " + scopeValue));
        repository.delete(e);
    }

    public static PolicyKey key(String key) {
        return PolicyKey.byKey(key).orElseThrow(() ->
                new ServiceException(404, "POLICY_NOT_FOUND", "Unknown policy '" + key + "'"));
    }

    private static Optional<String> scopeValue(PolicyScope scope, AccountSnapshot a) {
        return switch (scope) {
            case GLOBAL -> Optional.of(PolicySettingEntity.ANY);
            case ACCOUNT -> Optional.ofNullable(a).map(x -> String.valueOf(x.id()));
            case REGISTRATION_TYPE -> Optional.ofNullable(a).map(x -> x.profile().registrationType().name());
            case ACCOUNT_TYPE -> Optional.ofNullable(a).map(x -> x.type().name());
        };
    }

    private static String normalize(PolicyScope scope, String scopeValue) {
        if (scope == PolicyScope.GLOBAL) {
            return PolicySettingEntity.ANY;
        }
        if (scopeValue == null || scopeValue.isBlank()) {
            throw new ServiceException(400, "INVALID_REQUEST", "scopeValue is required for scope " + scope);
        }
        return scopeValue.trim().toUpperCase();
    }
}
