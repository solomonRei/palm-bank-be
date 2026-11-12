package com.palm.domain.eligibility;

import com.palm.domain.eligibility.chain.AccountRestrictionsHandler;
import com.palm.domain.eligibility.chain.AccountStatusHandler;
import com.palm.domain.eligibility.chain.AccountsExistHandler;
import com.palm.domain.eligibility.chain.AssetActiveHandler;
import com.palm.domain.eligibility.chain.AssetKnownHandler;
import com.palm.domain.eligibility.chain.BalanceHandler;
import com.palm.domain.eligibility.chain.CustodialAccountHandler;
import com.palm.domain.eligibility.chain.DistinctAccountsHandler;
import com.palm.domain.eligibility.chain.IraRulesHandler;
import com.palm.domain.eligibility.chain.KycVerifiedHandler;
import com.palm.domain.eligibility.chain.PositiveAmountHandler;
import com.palm.domain.eligibility.chain.ReceiverSupportsAssetHandler;
import com.palm.domain.eligibility.chain.RestrictedSecurityHandler;
import com.palm.domain.eligibility.chain.ThirdPartyAuthorizationHandler;
import com.palm.domain.eligibility.chain.ValidationContext;
import com.palm.domain.eligibility.chain.ValidationHandler;
import com.palm.domain.eligibility.strategy.AssetStrategyResolver;
import com.palm.domain.eligibility.strategy.CashEligibilityStrategy;
import com.palm.domain.eligibility.strategy.SecurityEligibilityStrategy;
import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;
import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetStatus;
import com.palm.domain.model.AssetType;
import com.palm.domain.model.RegistrationType;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AccountProfile;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.port.AssetCatalog;
import com.palm.domain.port.AuthorizationPort;
import com.palm.domain.port.AuthorizationType;
import com.palm.domain.port.TransferAuthorization;
import com.palm.domain.port.TransferHistoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Rules of the microservice edition: registration types, documents (LOA/SLOA), IRA, KYC, holds, Rule 144. */
class RegistrationRulesTest {

    static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    static final Asset USD = new Asset("USD", AssetType.CASH, "US Dollar", "USD", 2, AssetStatus.ACTIVE,
            BigDecimal.ONE, NOW);
    static final Asset ACME = new Asset("EDU-ACME", AssetType.SECURITY, "Acme", "USD", 0, AssetStatus.ACTIVE,
            new BigDecimal("125.50"), NOW);
    static final Asset LOCK = new Asset("EDU-LOCK", AssetType.SECURITY, "Locked", "USD", 0, AssetStatus.RESTRICTED,
            new BigDecimal("40"), NOW);

    static final AccountOwner A = new AccountOwner(1L, "Client-A", "PRIMARY", LocalDate.of(1985, 3, 10), true);
    static final AccountOwner B = new AccountOwner(2L, "Client-B", "PRIMARY", LocalDate.of(1990, 11, 20), true);
    static final AccountOwner C = new AccountOwner(3L, "Client-C", "PRIMARY", LocalDate.of(1962, 7, 1), true);
    static final AccountOwner D = new AccountOwner(4L, "Client-D", "PRIMARY", LocalDate.of(2001, 2, 14), true);

    Fake data;

    @BeforeEach
    void setUp() {
        data = new Fake();
        data.account(1, AccountType.BROKERAGE, RegistrationType.INDIVIDUAL, List.of(A), Map.of("USD", "20000", "EDU-ACME", "2000"));
        data.account(2, AccountType.BROKERAGE, RegistrationType.INDIVIDUAL, List.of(B), Map.of("USD", "100"));
        data.account(3, AccountType.BROKERAGE, RegistrationType.INDIVIDUAL, List.of(A), Map.of("USD", "10"));
        data.account(4, AccountType.BROKERAGE, RegistrationType.IRA_TRADITIONAL, List.of(C), Map.of("USD", "40000"));
        data.account(5, AccountType.BROKERAGE, RegistrationType.IRA_ROTH, List.of(D), Map.of("USD", "6000"));
        data.account(6, AccountType.BROKERAGE, RegistrationType.JOINT,
                List.of(A, new AccountOwner(2L, "Client-B", "JOINT", LocalDate.of(1990, 11, 20), true)), Map.of("USD", "12000"));
        data.account(7, AccountType.BROKERAGE, RegistrationType.INDIVIDUAL, List.of(D), Map.of("USD", "9000"));
        data.account(9, AccountType.BROKERAGE, RegistrationType.CUSTODIAL_UTMA,
                List.of(new AccountOwner(2L, "Client-B", "CUSTODIAN", LocalDate.of(1990, 11, 20), true),
                        new AccountOwner(6L, "Minor-F", "MINOR", LocalDate.of(2014, 9, 9), true)), Map.of("USD", "4000"));
        data.account(10, AccountType.BROKERAGE, RegistrationType.INDIVIDUAL,
                List.of(new AccountOwner(6L, "Minor-F", "PRIMARY", LocalDate.of(2014, 9, 9), true)), Map.of());
        data.account(12, AccountType.BROKERAGE, RegistrationType.IRA_SIMPLE, List.of(D), Map.of("USD", "3000"));
        data.profiles.put(12L, new AccountProfile(RegistrationType.IRA_SIMPLE, List.of(D), Set.of(), LocalDate.of(2025, 6, 1)));
        data.account(13, AccountType.BROKERAGE, RegistrationType.IRA_INHERITED, List.of(C), Map.of("USD", "15000"));
        data.account(14, AccountType.BROKERAGE, RegistrationType.INDIVIDUAL, List.of(C), Map.of("USD", "100000"));
        data.account(15, AccountType.BROKERAGE, RegistrationType.IRA_TRADITIONAL, List.of(D), Map.of());
    }

    @Test
    @DisplayName("Account hold (AML) blocks the transfer")
    void restrictedAccount() {
        data.profiles.put(2L, new AccountProfile(RegistrationType.INDIVIDUAL, List.of(B), Set.of("AML_HOLD"), null));
        assertThat(codes(check(1, 2, "USD", "10"))).contains(ReasonCode.ACCOUNT_RESTRICTED);
    }

    @Test
    @DisplayName("Owner without verified KYC blocks the transfer")
    void kycPending() {
        data.profiles.put(3L, new AccountProfile(RegistrationType.INDIVIDUAL,
                List.of(new AccountOwner(1L, "Client-A", "PRIMARY", null, false)), Set.of(), null));
        assertThat(codes(check(1, 3, "USD", "5"))).containsExactly(ReasonCode.KYC_NOT_VERIFIED);
    }

    @Test
    @DisplayName("Rule 144 legended security cannot move")
    void restrictedSecurity() {
        data.holdings.get(1L).put("EDU-LOCK", new BigDecimal("10"));
        assertThat(codes(check(1, 3, "EDU-LOCK", "1"))).containsExactly(ReasonCode.RESTRICTED_SECURITY);
    }

    @Test
    @DisplayName("First-party transfer between accounts of the same owner needs no document")
    void firstPartyNoDocuments() {
        EligibilityResult r = check(1, 3, "USD", "100");
        assertThat(r.isEligible()).isTrue();
        assertThat(r.getConditions()).isEmpty();
        assertThat(r.getCategory()).contains(TransferCategory.STANDARD);
    }

    @Test
    @DisplayName("Third-party transfer without LOA/SLOA: ELIGIBLE with DOCUMENT condition LOA_REQUIRED")
    void thirdPartyNeedsLoa() {
        EligibilityResult r = check(1, 2, "USD", "100");
        assertThat(r.isEligible()).isTrue();
        assertThat(r.getMissingDocuments()).extracting(Condition::code).containsExactly(ConditionCode.LOA_REQUIRED);
    }

    @Test
    @DisplayName("SLOA for the payee is preferred over a one-time LOA; amount over the SLOA limit falls back to LOA")
    void sloaPreferred() {
        data.auth(new TransferAuthorization(1L, AuthorizationType.SLOA, 1L, 2L, "USD", new BigDecimal("1000"), true, false));
        data.auth(new TransferAuthorization(2L, AuthorizationType.LOA, 1L, 2L, null, new BigDecimal("5000"), true, false));
        assertThat(check(1, 2, "USD", "500").getAuthorization()).contains(new AuthorizationRef(1L, AuthorizationType.SLOA));
        assertThat(check(1, 2, "USD", "2000").getAuthorization()).contains(new AuthorizationRef(2L, AuthorizationType.LOA));
    }

    @Test
    @DisplayName("Joint account: LOA must be signed by all owners")
    void jointSignatures() {
        data.auth(new TransferAuthorization(4L, AuthorizationType.LOA, 6L, 2L, null, new BigDecimal("5000"), false, false));
        EligibilityResult r = check(6, 2, "USD", "100");
        assertThat(r.getMissingDocuments()).extracting(Condition::code)
                .containsExactly(ConditionCode.ALL_OWNER_SIGNATURES_REQUIRED);
    }

    @Test
    @DisplayName("Third-party transfer worth >= 100 000 needs a Medallion Signature Guarantee (value = qty x price)")
    void medallion() {
        data.auth(new TransferAuthorization(2L, AuthorizationType.LOA, 1L, 2L, null, null, true, false));
        EligibilityResult r = check(1, 2, "EDU-ACME", "800"); // 800 x 125.50 = 100 400
        assertThat(r.getMissingDocuments()).extracting(Condition::code)
                .contains(ConditionCode.MEDALLION_GUARANTEE_REQUIRED);
    }

    @Test
    @DisplayName("UTMA money may only go to an account of the minor")
    void utma() {
        assertThat(codes(check(9, 2, "USD", "10"))).containsExactly(ReasonCode.UTMA_BENEFIT_RULE);
        assertThat(codes(check(9, 10, "USD", "10"))).isEmpty();
    }

    @Test
    @DisplayName("IRA contribution: cash only, own money, not into an inherited IRA")
    void contributionRules() {
        assertThat(codes(check(14, 4, "EDU-ACME", "1"))).contains(ReasonCode.IRA_INKIND_CONTRIBUTION);
        assertThat(codes(check(1, 4, "USD", "100"))).containsExactly(ReasonCode.IRA_THIRD_PARTY_FUNDS);
        assertThat(codes(check(14, 13, "USD", "100"))).containsExactly(ReasonCode.IRA_INHERITED_RESTRICTED);
    }

    @Test
    @DisplayName("IRA contribution limit 2026: 7 500 under 50, 8 600 with catch-up; earlier contributions count")
    void contributionLimit() {
        assertThat(codes(check(7, 15, "USD", "7500"))).isEmpty();
        assertThat(codes(check(7, 15, "USD", "7500.01"))).containsExactly(ReasonCode.IRA_CONTRIBUTION_LIMIT_EXCEEDED);
        assertThat(codes(check(14, 4, "USD", "8600"))).isEmpty(); // Client-C is 64
        data.contributions.put(3L, new BigDecimal("8000"));
        assertThat(codes(check(14, 4, "USD", "601"))).containsExactly(ReasonCode.IRA_CONTRIBUTION_LIMIT_EXCEEDED);
    }

    @Test
    @DisplayName("IRA distribution: form required, taxable; early penalty under 59 1/2")
    void distribution() {
        EligibilityResult older = check(4, 14, "USD", "1000");
        assertThat(older.getCategory()).contains(TransferCategory.IRA_DISTRIBUTION);
        assertThat(older.getMissingDocuments()).extracting(Condition::code)
                .containsExactly(ConditionCode.IRA_DISTRIBUTION_FORM_REQUIRED);
        assertThat(older.getWarnings()).extracting(Warning::code).containsExactly(WarningCode.IRA_DISTRIBUTION_TAXABLE);

        data.auth(new TransferAuthorization(5L, AuthorizationType.IRA_DISTRIBUTION_FORM, 5L, null, null, null, true, false));
        EligibilityResult young = check(5, 7, "USD", "1000"); // Roth, owner 25
        assertThat(young.getMissingDocuments()).isEmpty();
        assertThat(young.getWarnings()).extracting(Warning::code).containsExactly(WarningCode.EARLY_DISTRIBUTION_PENALTY);
        assertThat(codes(check(4, 2, "USD", "10"))).containsExactly(ReasonCode.IRA_DISTRIBUTION_THIRD_PARTY);
    }

    @Test
    @DisplayName("IRA to IRA: same owner, Roth never to pre-tax, SIMPLE 2-year rule, conversion warning")
    void iraToIra() {
        assertThat(codes(check(4, 15, "USD", "10"))).containsExactly(ReasonCode.IRA_OWNER_MISMATCH);
        assertThat(codes(check(5, 15, "USD", "10"))).containsExactly(ReasonCode.IRA_ROTH_TO_PRE_TAX);
        assertThat(codes(check(12, 15, "USD", "10"))).containsExactly(ReasonCode.SIMPLE_IRA_TWO_YEAR_RULE);
        EligibilityResult conversion = check(15, 5, "USD", "0.01");
        assertThat(conversion.getCategory()).contains(TransferCategory.ROTH_CONVERSION);
        assertThat(codes(conversion)).contains(ReasonCode.INSUFFICIENT_FUNDS);
        data.holdings.get(15L).put("USD", new BigDecimal("100"));
        assertThat(check(15, 5, "USD", "10").getWarnings()).extracting(Warning::code)
                .containsExactly(WarningCode.ROTH_CONVERSION_TAXABLE);
    }

    @Test
    @DisplayName("The monolith path (no profile data) is unaffected by the new rules")
    void unknownProfileUnaffected() {
        data.profiles.put(1L, AccountProfile.unknown());
        data.profiles.put(2L, AccountProfile.unknown());
        EligibilityResult r = check(1, 2, "USD", "100");
        assertThat(r.isEligible()).isTrue();
        assertThat(r.getConditions()).isEmpty();
    }

    // ------------------------------------------------------------------ helpers

    EligibilityResult check(long from, long to, String asset, String qty) {
        TransferRequest request = TransferRequest.draft(from, to, asset, new BigDecimal(qty), NOW).toBuilder().id(7L).build();
        EligibilityResult.Builder builder = EligibilityResult.builder().transferId(7L).rulesVersion("TEST").checkedAt(NOW);
        ValidationContext ctx = new ValidationContext(request, data, data, data, data, NOW, builder);
        chain().handle(ctx);
        if (!ctx.isStopped() && ctx.asset().isPresent()) {
            new AssetStrategyResolver(List.of(new CashEligibilityStrategy(), new SecurityEligibilityStrategy()))
                    .resolve(ctx.asset().get().getType()).evaluate(ctx);
        }
        return builder.build();
    }

    static List<ReasonCode> codes(EligibilityResult r) {
        return r.getReasons().stream().map(Reason::code).toList();
    }

    static ValidationHandler chain() {
        ValidationHandler head = new AccountsExistHandler();
        head.linkWith(new DistinctAccountsHandler())
                .linkWith(new AccountStatusHandler())
                .linkWith(new AccountRestrictionsHandler())
                .linkWith(new KycVerifiedHandler())
                .linkWith(new PositiveAmountHandler())
                .linkWith(new AssetKnownHandler())
                .linkWith(new AssetActiveHandler())
                .linkWith(new RestrictedSecurityHandler())
                .linkWith(new ReceiverSupportsAssetHandler())
                .linkWith(new BalanceHandler())
                .linkWith(new CustodialAccountHandler())
                .linkWith(new IraRulesHandler())
                .linkWith(new ThirdPartyAuthorizationHandler());
        return head;
    }

    static class Fake implements AccountDataPort, AssetCatalog, TransferHistoryPort, AuthorizationPort {
        final Map<Long, AccountType> types = new HashMap<>();
        final Map<Long, AccountProfile> profiles = new HashMap<>();
        final Map<Long, Map<String, BigDecimal>> holdings = new HashMap<>();
        final List<TransferAuthorization> auths = new ArrayList<>();
        final Map<Long, BigDecimal> contributions = new HashMap<>();

        void account(long id, AccountType type, RegistrationType reg, List<AccountOwner> owners, Map<String, String> h) {
            types.put(id, type);
            profiles.put(id, new AccountProfile(reg, owners, Set.of(), LocalDate.of(2015, 1, 1)));
            Map<String, BigDecimal> m = new HashMap<>();
            h.forEach((k, v) -> m.put(k, new BigDecimal(v)));
            holdings.put(id, m);
        }

        void auth(TransferAuthorization a) {
            auths.add(a);
        }

        @Override
        public Optional<AccountSnapshot> findAccount(Long id) {
            return Optional.ofNullable(types.get(id)).map(t -> new AccountSnapshot(id, "acc-" + id, t,
                    AccountStatus.ACTIVE, "USD", holdings.get(id), profiles.get(id)));
        }

        @Override
        public String sourceName() {
            return "fake";
        }

        @Override
        public Optional<Asset> findByCode(String code) {
            return List.of(USD, ACME, LOCK).stream().filter(a -> a.getCode().equals(code)).findFirst();
        }

        @Override
        public BigDecimal executedOutgoingSince(Long accountId, String assetCode, Instant since) {
            return BigDecimal.ZERO;
        }

        @Override
        public Optional<Long> findExecutedDuplicate(TransferRequest request, Instant since) {
            return Optional.empty();
        }

        @Override
        public BigDecimal iraContributionsSince(Long partyId, Instant since) {
            return contributions.getOrDefault(partyId, BigDecimal.ZERO);
        }

        @Override
        public List<TransferAuthorization> findActive(Long accountId, Instant at) {
            return auths.stream().filter(a -> a.accountId().equals(accountId)).toList();
        }
    }
}
