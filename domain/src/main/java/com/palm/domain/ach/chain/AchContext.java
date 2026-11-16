package com.palm.domain.ach.chain;

import com.palm.domain.ach.AchEnvironment;
import com.palm.domain.ach.AchRequest;
import com.palm.domain.ach.BankRelationshipSnapshot;
import com.palm.domain.ach.CashBalance;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.policy.PolicyKey;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.rules.RuleContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Data shared by the ACH chain handlers during one check. */
public class AchContext implements RuleContext {

    private final AchRequest request;
    private final AchEnvironment env;
    private final Instant now;
    private final EligibilityResult.Builder result;

    private AccountSnapshot account;
    private BankRelationshipSnapshot bank;
    private CashBalance cash;
    private boolean stopped;

    public AchContext(AchRequest request, AchEnvironment env, Instant now, EligibilityResult.Builder result) {
        this.request = Objects.requireNonNull(request);
        this.env = Objects.requireNonNull(env);
        this.now = Objects.requireNonNull(now);
        this.result = Objects.requireNonNull(result);
    }

    public AchRequest request() {
        return request;
    }

    public AchEnvironment env() {
        return env;
    }

    public Instant now() {
        return now;
    }

    /** Effective policy value for the account of the transfer. */
    public BigDecimal policy(PolicyKey key) {
        return env.policies().value(key, account);
    }

    public AccountSnapshot account() {
        return Objects.requireNonNull(account, "account is loaded by AchAccountExists");
    }

    public Optional<BankRelationshipSnapshot> bank() {
        return Optional.ofNullable(bank);
    }

    /** Cash of the account, loaded lazily once (a remote call in the microservice). */
    public CashBalance cash() {
        if (cash == null) {
            cash = env.cash().balance(request.accountId(), request.currency());
        }
        return cash;
    }

    void setAccount(AccountSnapshot account) {
        this.account = account;
    }

    void setBank(BankRelationshipSnapshot bank) {
        this.bank = bank;
    }

    public void reject(ReasonCode code, String message, String rule) {
        result.addReason(code, message, rule);
    }

    @Override
    public EligibilityResult.Builder result() {
        return result;
    }

    @Override
    public void stop(String rule) {
        stopped = true;
        result.stoppedAtRule(rule);
    }

    @Override
    public boolean isStopped() {
        return stopped;
    }
}
