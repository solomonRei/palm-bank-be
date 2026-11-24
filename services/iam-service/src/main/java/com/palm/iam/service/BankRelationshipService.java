package com.palm.iam.service;

import com.palm.iam.entity.AccountEntity;
import com.palm.iam.entity.BankRelationshipEntity;
import com.palm.iam.model.AccountStatus;
import com.palm.iam.model.BankRelationshipStatus;
import com.palm.iam.model.OwnerRole;
import com.palm.iam.repository.BankRelationshipRepository;
import com.palm.iam.support.AbaRoutingNumber;
import com.palm.iam.web.dto.BankRelationshipResponse;
import com.palm.iam.web.dto.CreateBankRelationshipRequest;
import com.palm.iam.web.dto.MicroDepositsResponse;
import com.palm.iam.web.error.IamException;
import com.palm.messaging.Topology;
import com.palm.messaging.contract.Contracts.BankRelationshipChanged;
import com.palm.messaging.outbox.OutboxWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * ACH bank relationships (modelled on broker APIs such as Alpaca's): one active relationship per account,
 * first-party name check, micro-deposit verification with three attempts. Every status change publishes
 * {@code BankRelationshipChanged} with routing key {@code iam.bank-relationship.<status>} via the outbox.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BankRelationshipService {

    /** Owners whose name may appear on the bank account (first-party money only). */
    private static final Set<OwnerRole> BENEFICIAL = EnumSet.of(OwnerRole.PRIMARY, OwnerRole.JOINT, OwnerRole.MINOR);
    private static final Set<BankRelationshipStatus> ACTIVE =
            EnumSet.of(BankRelationshipStatus.PENDING, BankRelationshipStatus.APPROVED);

    private final BankRelationshipRepository relationships;
    private final AccountService accountService;
    private final ProfileService profileService;
    private final IamMapper mapper;
    private final OutboxWriter outbox;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<BankRelationshipResponse> list(Long accountId) {
        accountService.load(accountId);
        return relationships.findByAccountIdOrderByIdAsc(accountId).stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public BankRelationshipResponse get(Long id) {
        return mapper.toResponse(load(id));
    }

    @Transactional
    public BankRelationshipResponse create(Long accountId, CreateBankRelationshipRequest req) {
        AccountEntity account = accountService.load(accountId);
        if (account.getStatus() == AccountStatus.CLOSED) {
            throw IamException.conflict("ACCOUNT_CLOSED", "Account " + accountId + " is closed");
        }
        String routing = req.routingNumber().trim();
        if (!AbaRoutingNumber.isValid(routing)) {
            throw new IamException(HttpStatus.BAD_REQUEST, "INVALID_ROUTING_NUMBER",
                    "routingNumber must be 9 digits with a valid ABA checksum");
        }
        if (relationships.existsByAccountIdAndStatusIn(accountId, ACTIVE)) {
            throw IamException.conflict("BANK_RELATIONSHIP_EXISTS", "The account already has an active relationship");
        }
        String ownerName = req.accountOwnerName().trim().replaceAll("\\s+", " ");
        boolean matches = account.getOwners().stream()
                .filter(o -> BENEFICIAL.contains(o.getRole()))
                .map(o -> normalize(profileService.fullName(o.getParty())))
                .anyMatch(normalize(ownerName)::equals);

        BankRelationshipEntity b = new BankRelationshipEntity();
        b.setAccountId(accountId);
        b.setAccountOwnerName(ownerName);
        b.setOwnerNameMatches(matches);
        b.setStatus(matches ? BankRelationshipStatus.PENDING : BankRelationshipStatus.REJECTED);
        b.setBankName(req.bankName().trim());
        b.setRoutingNumber(routing);
        b.setAccountNumber(req.accountNumber());
        b.setAccountNumberLast4(req.accountNumber().substring(req.accountNumber().length() - 4));
        b.setBankAccountType(req.bankAccountType());
        b.setNickname(req.nickname() == null || req.nickname().isBlank() ? null : req.nickname().trim());
        b.setCreatedAt(clock.instant());
        BankRelationshipEntity saved = relationships.save(b);
        publish(saved, null);
        log.info("Bank relationship {} for account {} created as {}", saved.getId(), accountId, saved.getStatus());
        return mapper.toResponse(saved);
    }

    /** Sandbox only: the two deterministic micro-deposit amounts the "bank" sent. */
    @Transactional(readOnly = true)
    public MicroDepositsResponse microDeposits(Long id) {
        return new MicroDepositsResponse(expectedAmounts(load(id).getId()));
    }

    /**
     * Failed attempts must be persisted although the response is an error, hence {@code noRollbackFor}.
     */
    @Transactional(noRollbackFor = IamException.class)
    public BankRelationshipResponse verify(Long id, List<BigDecimal> amounts) {
        BankRelationshipEntity b = load(id);
        if (b.getStatus() != BankRelationshipStatus.PENDING) {
            throw IamException.conflict("INVALID_STATUS",
                    "Bank relationship " + id + " is " + b.getStatus() + ", only PENDING can be verified");
        }
        b.setVerificationAttempts(b.getVerificationAttempts() + 1);
        if (sameAmounts(amounts, expectedAmounts(id))) {
            b.setStatus(BankRelationshipStatus.APPROVED);
            b.setApprovedAt(clock.instant());
            publish(b, BankRelationshipStatus.PENDING);
            return mapper.toResponse(b);
        }
        int left = BankRelationshipEntity.MAX_VERIFICATION_ATTEMPTS - b.getVerificationAttempts();
        if (left <= 0) {
            b.setStatus(BankRelationshipStatus.REJECTED);
            publish(b, BankRelationshipStatus.PENDING);
            throw IamException.conflict("VERIFICATION_FAILED",
                    "Micro-deposit amounts do not match; relationship rejected after "
                            + BankRelationshipEntity.MAX_VERIFICATION_ATTEMPTS + " failed attempts");
        }
        throw IamException.conflict("VERIFICATION_FAILED",
                "Micro-deposit amounts do not match; " + left + " attempt(s) left");
    }

    @Transactional
    public BankRelationshipResponse cancel(Long id) {
        BankRelationshipEntity b = load(id);
        if (!b.getStatus().isActive()) {
            throw IamException.conflict("INVALID_STATUS", "Bank relationship " + id + " is already " + b.getStatus());
        }
        BankRelationshipStatus previous = b.getStatus();
        b.setStatus(BankRelationshipStatus.CANCELED);
        publish(b, previous);
        return mapper.toResponse(b);
    }

    static List<BigDecimal> expectedAmounts(long id) {
        return List.of(cents((id * 37) % 89 + 10), cents((id * 53) % 83 + 11));
    }

    private static BigDecimal cents(long c) {
        return BigDecimal.valueOf(c, 2);
    }

    private static boolean sameAmounts(List<BigDecimal> given, List<BigDecimal> expected) {
        List<BigDecimal> a = given.stream().map(BigDecimal::stripTrailingZeros).sorted().toList();
        List<BigDecimal> e = expected.stream().map(BigDecimal::stripTrailingZeros).sorted().toList();
        if (a.size() != e.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).compareTo(e.get(i)) != 0) {
                return false;
            }
        }
        return true;
    }

    private static String normalize(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private void publish(BankRelationshipEntity b, BankRelationshipStatus previous) {
        Instant now = clock.instant();
        outbox.enqueue(Topology.EVENTS, Topology.RK_BANK + b.getStatus().name().toLowerCase(Locale.ROOT),
                BankRelationshipChanged.TYPE, "bank-relationship-" + b.getId(),
                new BankRelationshipChanged(b.getId(), b.getAccountId(), b.getStatus().name(),
                        previous == null ? null : previous.name(), b.getBankName(), b.getAccountNumberLast4(),
                        b.getNickname(), now));
    }

    private BankRelationshipEntity load(Long id) {
        return relationships.findById(id).orElseThrow(() ->
                IamException.notFound("BANK_RELATIONSHIP_NOT_FOUND", "Bank relationship " + id + " not found"));
    }
}
