package com.palm.iam.service;

import com.palm.iam.entity.AccountConfigurationEntity;
import com.palm.iam.entity.AccountEntity;
import com.palm.iam.entity.AccountOwnerEntity;
import com.palm.iam.entity.RestrictionEntity;
import com.palm.iam.model.AccountStatus;
import com.palm.iam.model.RestrictionCode;
import com.palm.iam.repository.AccountConfigurationRepository;
import com.palm.iam.repository.AccountRepository;
import com.palm.iam.web.dto.AccountInfo;
import com.palm.iam.web.dto.CreateAccountRequest;
import com.palm.iam.web.error.IamException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accounts;
    private final AccountConfigurationRepository configurations;
    private final PartyService partyService;
    private final IamMapper mapper;
    private final AccessService access;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<AccountInfo> list() {
        java.util.Set<Long> visible = access.visibleAccountsOfCaller();
        return accounts.findAll(Sort.by("id")).stream().filter(a -> visible == null || visible.contains(a.getId()))
                .map(mapper::toInfo).toList();
    }

    @Transactional(readOnly = true)
    public AccountInfo get(Long id) {
        return mapper.toInfo(load(id));
    }

    @Transactional
    public AccountInfo create(CreateAccountRequest req) {
        String num = req.accountNum() == null || req.accountNum().isBlank() ? newAccountNum() : req.accountNum().trim();
        if (accounts.existsByAccountNum(num)) {
            throw IamException.conflict("DUPLICATE_ACCOUNT_NUMBER", "Account number " + num + " already exists");
        }
        AccountEntity a = new AccountEntity();
        a.setAccountNum(num);
        a.setAccountType(req.accountType());
        a.setRegistrationType(req.registrationType());
        a.setStatus(AccountStatus.ACTIVE);
        a.setSettlementCurrency(req.settlementCurrency());
        a.setOpenedAt(LocalDate.now(clock));
        Set<Long> seen = new HashSet<>();
        for (CreateAccountRequest.OwnerRequest o : req.owners()) {
            if (!seen.add(o.partyId())) {
                throw IamException.badRequest("Party " + o.partyId() + " is listed twice as owner");
            }
            a.addOwner(new AccountOwnerEntity(partyService.load(o.partyId()), o.role()));
        }
        AccountEntity saved = accounts.save(a);
        // every account starts with the default money-movement configuration (everything allowed)
        configurations.save(AccountConfigurationEntity.defaults(saved.getId(), "system", clock.instant()));
        log.info("Created account {} ({}, {})", saved.getAccountNum(), saved.getAccountType(), saved.getRegistrationType());
        return mapper.toInfo(saved);
    }

    @Transactional
    public AccountInfo changeStatus(Long id, AccountStatus status) {
        AccountEntity a = load(id);
        a.setStatus(status);
        return mapper.toInfo(a);
    }

    /** Idempotent: adding a restriction that is already present changes nothing. */
    @Transactional
    public AccountInfo addRestriction(Long id, RestrictionCode code, String reason) {
        AccountEntity a = load(id);
        if (a.findRestriction(code).isEmpty()) {
            a.addRestriction(new RestrictionEntity(code, reason, clock.instant()));
            accounts.flush();
        }
        return mapper.toInfo(a);
    }

    /** Idempotent: removing an absent restriction changes nothing. */
    @Transactional
    public AccountInfo removeRestriction(Long id, RestrictionCode code) {
        AccountEntity a = load(id);
        a.findRestriction(code).ifPresent(a.getRestrictions()::remove);
        return mapper.toInfo(a);
    }

    @Transactional(readOnly = true)
    public boolean exists(Long id) {
        return accounts.existsById(id);
    }

    AccountEntity load(Long id) {
        return accounts.findById(id)
                .orElseThrow(() -> IamException.notFound("ACCOUNT_NOT_FOUND", "Account " + id + " not found"));
    }

    private String newAccountNum() {
        String num;
        do {
            num = "MD" + String.format("%06d", RANDOM.nextInt(1_000_000)) + (char) ('A' + RANDOM.nextInt(26));
        } while (accounts.existsByAccountNum(num));
        return num;
    }
}
