package com.palm.eligibility.web;

import com.palm.domain.policy.PolicyKey;
import com.palm.domain.policy.PolicyScope;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountSnapshot;
import com.palm.eligibility.client.IamClient;
import com.palm.eligibility.client.dto.IamDtos.User;
import com.palm.eligibility.persistence.PolicySettingEntity;
import com.palm.eligibility.policy.PolicyService;
import com.palm.eligibility.service.ServiceException;
import com.palm.eligibility.web.dto.Dtos.EffectivePolicy;
import com.palm.eligibility.web.dto.Dtos.PolicyCatalogItem;
import com.palm.eligibility.web.dto.Dtos.PolicyOverrideView;
import com.palm.eligibility.web.dto.Dtos.PolicyPutRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Tag(name = "Policies", description = "Rule parameters: code defaults with overrides per account, registration, account type")
@RestController
@RequestMapping("/api/policies")
@RequiredArgsConstructor
public class PolicyController {

    public static final String ADMIN_ROLE = com.palm.eligibility.service.Actors.HO;

    private final PolicyService policies;
    private final AccountDataPort accounts;
    private final IamClient iam;
    private final com.palm.eligibility.service.Actors actors;

    @Operation(summary = "Catalog: every policy key with its code default and overrides")
    @GetMapping
    public List<PolicyCatalogItem> catalog() {
        List<PolicySettingEntity> overrides = policies.overrides();
        return Arrays.stream(PolicyKey.values()).map(k -> {
            Map<String, java.math.BigDecimal> byType = new TreeMap<>();
            k.codeDefaultsByAccountType().forEach((t, v) -> byType.put(t.name(), v));
            return new PolicyCatalogItem(k.key(), k.description(), k.codeDefault(null), byType,
                    overrides.stream().filter(o -> o.getPolicyKey().equals(k.key())).map(PolicyController::view).toList());
        }).toList();
    }

    @Operation(summary = "Effective values for an account (or global without accountId) and where each comes from")
    @GetMapping("/effective")
    public List<EffectivePolicy> effective(@RequestParam(required = false) Long accountId) {
        AccountSnapshot account = accountId == null ? null : accounts.findAccount(accountId)
                .orElseThrow(() -> new ServiceException(404, "ACCOUNT_NOT_FOUND", "Account " + accountId + " not found"));
        return policies.effective(account).stream()
                .map(r -> new EffectivePolicy(r.key().key(), r.value(), r.source())).toList();
    }

    @Operation(summary = "Set an override (Home Office users only)")
    @PutMapping("/{key}")
    public PolicyOverrideView put(@PathVariable String key, @Valid @RequestBody PolicyPutRequest request) {
        String by = actors.requireHo(request.updatedBy(), "HO_REQUIRED").username();
        return view(policies.put(PolicyService.key(key), request.scope(), request.scopeValue(), request.value(), by));
    }

    @Operation(summary = "Remove an override; the next level (or the code default) applies again")
    @DeleteMapping("/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String key, @RequestParam PolicyScope scope,
                       @RequestParam(required = false) String scopeValue,
                       @RequestParam(required = false) String deletedBy) {
        actors.requireHo(deletedBy, "HO_REQUIRED");
        policies.delete(PolicyService.key(key), scope, scopeValue);
    }

    private static PolicyOverrideView view(PolicySettingEntity e) {
        return new PolicyOverrideView(e.getScope().name(), e.getScopeValue(), e.getValue().stripTrailingZeros(),
                e.getUpdatedBy(), e.getUpdatedAt());
    }
}
