package com.palm.domain.ach;

import com.palm.domain.ach.chain.AchChain;
import com.palm.domain.eligibility.ConditionCode;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.Reason;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.TransferCategory;
import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;
import com.palm.domain.model.RegistrationType;
import com.palm.domain.policy.Policies;
import com.palm.domain.policy.PolicyKey;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AccountProfile;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.port.MoneyMovementSettings;
import com.palm.domain.port.TransferHistoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** ACH chain: bank link, entitlements, cooling-off, withdrawable cash, return block, IRA tax year, approval. */
class AchChainTest {

    static final Instant NOW = Instant.parse("2026-12-01T15:00:00Z");
    static final AccountOwner ANNA = new AccountOwner(1L, "Client-A", "PRIMARY", LocalDate.of(1985, 3, 10), true);

    final AchChain chain = new AchChain("TEST");
    final Map<Long, AccountSnapshot> accounts = new HashMap<>();
    final Map<Long, BankRelationshipSnapshot> banks = new HashMap<>();
    CashBalance cash = new CashBalance("USD", new BigDecimal("5000"), new BigDecimal("5000"), BigDecimal.ZERO);
    BigDecimal submittedToday = BigDecimal.ZERO;
    Optional<AchReturn> lastReturn = Optional.empty();
    Policies policies = Policies.DEFAULTS;

    @BeforeEach
    void setUp() {
        account(1, RegistrationType.INDIVIDUAL, MoneyMovementSettings.DEFAULTS, AccountStatus.ACTIVE);
        bank(10, 1, BankRelationshipStatus.APPROVED, true, NOW.minus(Duration.ofDays(60)));
    }

    @Test
    @DisplayName("approved first-party link, enough withdrawable cash -> ELIGIBLE")
    void happyWithdrawal() {
        EligibilityResult r = check(1, 10, AchDirection.OUTGOING, "1000");
        assertThat(r.isEligible()).isTrue();
        assertThat(r.getCheckedRules()).startsWith("AchAccountExists", "AchAccountStatus", "AchEntitlement");
    }

    @Test
    @DisplayName("link of another account or unknown -> STOP at BankRelationshipValid")
    void unknownLink() {
        EligibilityResult r = check(1, 99, AchDirection.INCOMING, "100");
        assertThat(codes(r)).containsExactly(ReasonCode.BANK_RELATIONSHIP_NOT_FOUND);
        assertThat(r.getStoppedAtRule()).contains("BankRelationshipValid");
    }

    @Test
    @DisplayName("PENDING link and a bank account in another name are both reported")
    void pendingThirdPartyLink() {
        bank(11, 1, BankRelationshipStatus.PENDING, false, null);
        assertThat(codes(check(1, 11, AchDirection.INCOMING, "100")))
                .containsExactlyInAnyOrder(ReasonCode.BANK_RELATIONSHIP_NOT_APPROVED, ReasonCode.THIRD_PARTY_BANK_ACCOUNT);
    }

    @Test
    @DisplayName("withdrawal to a link approved 2 days ago -> BANK_COOLING_OFF; deposit is fine")
    void coolingOff() {
        bank(12, 1, BankRelationshipStatus.APPROVED, true, NOW.minus(Duration.ofDays(2)));
        assertThat(codes(check(1, 12, AchDirection.OUTGOING, "100"))).containsExactly(ReasonCode.BANK_COOLING_OFF);
        assertThat(check(1, 12, AchDirection.INCOMING, "100").isEligible()).isTrue();
    }

    @Test
    @DisplayName("cooling-off is a policy: 0 days for this account lifts it")
    void coolingOffPolicyOverride() {
        bank(12, 1, BankRelationshipStatus.APPROVED, true, NOW.minus(Duration.ofDays(2)));
        policies = (key, account) -> key == PolicyKey.ACH_COOLING_OFF_DAYS && account != null && account.id() == 1
                ? BigDecimal.ZERO : Policies.DEFAULTS.value(key, account);
        assertThat(check(1, 12, AchDirection.OUTGOING, "100").isEligible()).isTrue();
    }

    @Test
    @DisplayName("deposit on hold is not withdrawable")
    void withdrawable() {
        cash = new CashBalance("USD", new BigDecimal("5000"), new BigDecimal("1500"), new BigDecimal("3500"));
        EligibilityResult r = check(1, 10, AchDirection.OUTGOING, "2000");
        assertThat(codes(r)).containsExactly(ReasonCode.INSUFFICIENT_WITHDRAWABLE);
        assertThat(r.getReasons().get(0).message()).contains("1500", "3500");
    }

    @Test
    @DisplayName("recent ACH return blocks withdrawals, not deposits")
    void returnBlock() {
        lastReturn = Optional.of(new AchReturn(7L, "R01", NOW.minus(Duration.ofDays(3))));
        assertThat(codes(check(1, 10, AchDirection.OUTGOING, "100"))).containsExactly(ReasonCode.RECENT_ACH_RETURN);
        assertThat(check(1, 10, AchDirection.INCOMING, "100").isEligible()).isTrue();
    }

    @Test
    @DisplayName("account configuration: withdrawals disabled, suspended account")
    void entitlements() {
        account(2, RegistrationType.INDIVIDUAL, new MoneyMovementSettings(true, false, true, true, true, true, false), AccountStatus.ACTIVE);
        bank(20, 2, BankRelationshipStatus.APPROVED, true, NOW.minus(Duration.ofDays(60)));
        assertThat(codes(check(2, 20, AchDirection.OUTGOING, "100"))).containsExactly(ReasonCode.ACH_DIRECTION_DISABLED);
        account(3, RegistrationType.INDIVIDUAL, new MoneyMovementSettings(true, true, true, true, true, true, true), AccountStatus.ACTIVE);
        bank(30, 3, BankRelationshipStatus.APPROVED, true, NOW.minus(Duration.ofDays(60)));
        assertThat(codes(check(3, 30, AchDirection.INCOMING, "100"))).containsExactly(ReasonCode.TRANSFERS_SUSPENDED);
    }

    @Test
    @DisplayName("FROZEN account: deposits accepted, withdrawals blocked")
    void frozen() {
        account(4, RegistrationType.INDIVIDUAL, MoneyMovementSettings.DEFAULTS, AccountStatus.FROZEN);
        bank(40, 4, BankRelationshipStatus.APPROVED, true, NOW.minus(Duration.ofDays(60)));
        assertThat(check(4, 40, AchDirection.INCOMING, "100").isEligible()).isTrue();
        assertThat(codes(check(4, 40, AchDirection.OUTGOING, "100"))).containsExactly(ReasonCode.ACCOUNT_NOT_ACTIVE);
    }

    @Test
    @DisplayName("daily withdrawal limit counts what was already submitted today")
    void dailyLimit() {
        cash = new CashBalance("USD", new BigDecimal("90000"), new BigDecimal("90000"), BigDecimal.ZERO);
        submittedToday = new BigDecimal("24500");
        assertThat(codes(check(1, 10, AchDirection.OUTGOING, "600"))).containsExactly(ReasonCode.DAILY_LIMIT_EXCEEDED);
    }

    @Test
    @DisplayName("withdrawal from 10 000 needs approval (condition, still ELIGIBLE)")
    void approval() {
        cash = new CashBalance("USD", new BigDecimal("90000"), new BigDecimal("90000"), BigDecimal.ZERO);
        EligibilityResult r = check(1, 10, AchDirection.OUTGOING, "10000");
        assertThat(r.isEligible()).isTrue();
        assertThat(r.isApprovalRequired()).isTrue();
    }

    @Test
    @DisplayName("IRA deposit: contribution for the current year; prior year after April 15 -> IRA_TAX_YEAR_INVALID")
    void iraTaxYear() {
        account(5, RegistrationType.IRA_ROTH, MoneyMovementSettings.DEFAULTS, AccountStatus.ACTIVE);
        bank(50, 5, BankRelationshipStatus.APPROVED, true, NOW.minus(Duration.ofDays(60)));
        EligibilityResult ok = check(5, 50, AchDirection.INCOMING, "1000");
        assertThat(ok.isEligible()).isTrue();
        assertThat(ok.getCategory()).contains(TransferCategory.IRA_CONTRIBUTION);
        EligibilityResult prior = chain.evaluate(new AchRequest(1L, 5L, 50L, AchDirection.INCOMING,
                new BigDecimal("1000"), "USD", 2025), env(), NOW);
        assertThat(codes(prior)).containsExactly(ReasonCode.IRA_TAX_YEAR_INVALID);
        assertThat(codes(check(5, 50, AchDirection.INCOMING, "9000"))).containsExactly(ReasonCode.IRA_CONTRIBUTION_LIMIT_EXCEEDED);
    }

    @Test
    @DisplayName("IRA withdrawal = distribution: form required, tax warnings")
    void iraDistribution() {
        account(6, RegistrationType.IRA_TRADITIONAL, MoneyMovementSettings.DEFAULTS, AccountStatus.ACTIVE);
        bank(60, 6, BankRelationshipStatus.APPROVED, true, NOW.minus(Duration.ofDays(60)));
        EligibilityResult r = check(6, 60, AchDirection.OUTGOING, "500");
        assertThat(r.isEligible()).isTrue();
        assertThat(r.getMissingDocuments()).extracting(c -> c.code()).containsExactly(ConditionCode.IRA_DISTRIBUTION_FORM_REQUIRED);
        assertThat(r.getWarnings()).isNotEmpty();
    }

    // ---------------------------------------------------------------- fixtures

    EligibilityResult check(long account, long bank, AchDirection direction, String amount) {
        return chain.evaluate(new AchRequest(1L, account, bank, direction, new BigDecimal(amount), "USD", null), env(), NOW);
    }

    static List<ReasonCode> codes(EligibilityResult r) {
        return r.getReasons().stream().map(Reason::code).toList();
    }

    void account(long id, RegistrationType type, MoneyMovementSettings settings, AccountStatus status) {
        accounts.put(id, new AccountSnapshot(id, "acc-" + id, AccountType.BROKERAGE, status, "USD", Map.of("USD", BigDecimal.TEN),
                new AccountProfile(type, List.of(ANNA), Set.of(), LocalDate.of(2020, 1, 1), settings)));
    }

    void bank(long id, long account, BankRelationshipStatus status, boolean nameMatches, Instant approvedAt) {
        banks.put(id, new BankRelationshipSnapshot(id, account, status, nameMatches, "Demo Bank", "6789", approvedAt));
    }

    AchEnvironment env() {
        AchHistoryPort history = new AchHistoryPort() {
            @Override
            public BigDecimal submittedSince(Long accountId, AchDirection direction, Instant since) {
                return submittedToday;
            }

            @Override
            public Optional<AchReturn> lastReturnSince(Long accountId, Instant since) {
                return lastReturn.filter(r -> !r.returnedAt().isBefore(since));
            }

            @Override
            public Optional<Long> findDuplicate(AchRequest request, Instant since) {
                return Optional.empty();
            }
        };
        TransferHistoryPort transfers = new TransferHistoryPort() {
            @Override
            public BigDecimal executedOutgoingSince(Long accountId, String assetCode, Instant since) {
                return BigDecimal.ZERO;
            }

            @Override
            public Optional<Long> findExecutedDuplicate(com.palm.domain.model.TransferRequest request, Instant since) {
                return Optional.empty();
            }
        };
        com.palm.domain.port.AccountDataPort accountPort = new com.palm.domain.port.AccountDataPort() {
            @Override
            public Optional<AccountSnapshot> findAccount(Long accountId) {
                return Optional.ofNullable(accounts.get(accountId));
            }

            @Override
            public String sourceName() {
                return "test";
            }
        };
        return new AchEnvironment(accountPort, id -> Optional.ofNullable(banks.get(id)),
                (id, ccy) -> cash, history, transfers, null, policies);
    }
}
