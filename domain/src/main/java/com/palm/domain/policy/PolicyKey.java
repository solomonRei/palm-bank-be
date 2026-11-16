package com.palm.domain.policy;

import com.palm.domain.model.AccountType;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Tunable parameters of the rules. The code owns the defaults; a deployment may override them
 * per GLOBAL / ACCOUNT_TYPE / REGISTRATION_TYPE / ACCOUNT scope without changing code
 * (EligibilityService stores overrides in its database). The monolith runs on the defaults.
 */
public enum PolicyKey {

    CASH_APPROVAL_THRESHOLD("cash.approval-threshold", "3000", "Cash journals from this amount need a four-eyes approval"),
    CASH_SINGLE_LIMIT("cash.single-transfer-limit", "1000000", "Maximum amount of one cash journal"),
    CASH_DAILY_LIMIT("cash.daily-limit", "50000", "Outgoing cash per calendar day (UTC), per sender account type",
            Map.of(AccountType.CURRENT, "5000", AccountType.BROKERAGE, "50000", AccountType.CUSTODY, "0")),
    SECURITY_APPROVAL_UNITS("security.approval-threshold-units", "100", "Security deliveries from this many units need approval"),
    SECURITY_MAX_UNITS("security.max-units", "100000", "Maximum units of one security delivery"),
    MEDALLION_THRESHOLD("third-party.medallion-threshold", "100000", "Third-party transfers worth this much need a Medallion Signature Guarantee"),
    DUPLICATE_WINDOW_MINUTES("duplicate.window-minutes", "10", "An identical executed transfer within this window is a duplicate"),
    ACH_DEPOSIT_DAILY_LIMIT("ach.deposit.daily-limit", "50000", "ACH deposits per calendar day"),
    ACH_WITHDRAWAL_DAILY_LIMIT("ach.withdrawal.daily-limit", "25000", "ACH withdrawals per calendar day"),
    ACH_SINGLE_LIMIT("ach.single-limit", "100000", "Maximum amount of one ACH transfer"),
    ACH_COOLING_OFF_DAYS("ach.new-bank.cooling-off-days", "7", "No withdrawals to a bank link approved fewer days ago"),
    ACH_WITHDRAWAL_APPROVAL_THRESHOLD("ach.withdrawal.approval-threshold", "10000", "ACH withdrawals from this amount need approval"),
    ACH_RETURN_BLOCK_DAYS("ach.return-block-days", "30", "Withdrawals are blocked this many days after an ACH return");

    private final String key;
    private final BigDecimal codeDefault;
    private final String description;
    private final Map<AccountType, BigDecimal> byAccountType = new EnumMap<>(AccountType.class);

    PolicyKey(String key, String codeDefault, String description) {
        this(key, codeDefault, description, Map.of());
    }

    PolicyKey(String key, String codeDefault, String description, Map<AccountType, String> byAccountType) {
        this.key = key;
        this.codeDefault = new BigDecimal(codeDefault);
        this.description = description;
        byAccountType.forEach((t, v) -> this.byAccountType.put(t, new BigDecimal(v)));
    }

    public String key() {
        return key;
    }

    public String description() {
        return description;
    }

    /** Default in code; some keys differ by account type. */
    public BigDecimal codeDefault(AccountType type) {
        return type == null ? codeDefault : byAccountType.getOrDefault(type, codeDefault);
    }

    public Map<AccountType, BigDecimal> codeDefaultsByAccountType() {
        return Map.copyOf(byAccountType);
    }

    public static Optional<PolicyKey> byKey(String key) {
        return Arrays.stream(values()).filter(k -> k.key.equals(key)).findFirst();
    }
}
