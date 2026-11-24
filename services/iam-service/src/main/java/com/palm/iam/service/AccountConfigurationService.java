package com.palm.iam.service;

import com.palm.iam.entity.AccountConfigurationEntity;
import com.palm.iam.entity.UserEntity;
import com.palm.iam.model.Role;
import com.palm.iam.repository.AccountConfigurationRepository;
import com.palm.iam.repository.UserRepository;
import com.palm.iam.web.dto.AccountConfigurationPatchRequest;
import com.palm.iam.web.dto.AccountConfigurationResponse;
import com.palm.iam.web.error.IamException;
import com.palm.messaging.Topology;
import com.palm.messaging.contract.Contracts.AccountConfigurationChanged;
import com.palm.messaging.outbox.OutboxWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Per-account money-movement switches; only an active Home Office (HO) user may change them (four-eyes is out of scope). */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountConfigurationService {

    private final AccountConfigurationRepository configurations;
    private final AccountService accountService;
    private final AccessService access;
    private final IamMapper mapper;
    private final OutboxWriter outbox;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AccountConfigurationResponse get(Long accountId) {
        accountService.load(accountId);
        return mapper.toResponse(configurations.findById(accountId)
                .orElseGet(() -> AccountConfigurationEntity.defaults(accountId, null, clock.instant())));
    }

    @Transactional
    public AccountConfigurationResponse patch(Long accountId, AccountConfigurationPatchRequest req) {
        accountService.load(accountId);
        String admin = access.requireHo(req.updatedBy()).getUsername();
        Instant now = clock.instant();
        AccountConfigurationEntity c = configurations.findById(accountId)
                .orElseGet(() -> AccountConfigurationEntity.defaults(accountId, admin, now));
        List<String> changed = new ArrayList<>();
        set(req.achDepositEnabled(), c::isAchDepositEnabled, c::setAchDepositEnabled, "achDepositEnabled", changed);
        set(req.achWithdrawalEnabled(), c::isAchWithdrawalEnabled, c::setAchWithdrawalEnabled, "achWithdrawalEnabled", changed);
        set(req.journalsInEnabled(), c::isJournalsInEnabled, c::setJournalsInEnabled, "journalsInEnabled", changed);
        set(req.journalsOutEnabled(), c::isJournalsOutEnabled, c::setJournalsOutEnabled, "journalsOutEnabled", changed);
        set(req.securitiesTransferOutEnabled(), c::isSecuritiesTransferOutEnabled, c::setSecuritiesTransferOutEnabled,
                "securitiesTransferOutEnabled", changed);
        set(req.thirdPartyTransfersEnabled(), c::isThirdPartyTransfersEnabled, c::setThirdPartyTransfersEnabled,
                "thirdPartyTransfersEnabled", changed);
        set(req.transfersSuspended(), c::isTransfersSuspended, c::setTransfersSuspended, "transfersSuspended", changed);
        if (changed.isEmpty()) {
            return mapper.toResponse(c);
        }
        c.setUpdatedBy(admin);
        c.setUpdatedAt(now);
        AccountConfigurationEntity saved = configurations.save(c);
        outbox.enqueue(Topology.EVENTS, Topology.RK_ACCOUNT_CONFIG_CHANGED, AccountConfigurationChanged.TYPE,
                "account-" + accountId, new AccountConfigurationChanged(accountId, List.copyOf(changed), admin, now));
        log.info("Account {} configuration changed by {}: {}", accountId, admin, changed);
        return mapper.toResponse(saved);
    }

    private static void set(Boolean value, Supplier<Boolean> getter, Consumer<Boolean> setter, String field,
                            List<String> changed) {
        if (value != null && value != getter.get().booleanValue()) {
            setter.accept(value);
            changed.add(field);
        }
    }
}
