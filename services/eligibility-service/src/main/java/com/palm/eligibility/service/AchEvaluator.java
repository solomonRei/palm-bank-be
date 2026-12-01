package com.palm.eligibility.service;

import com.palm.domain.ach.AchEnvironment;
import com.palm.domain.ach.AchHistoryPort;
import com.palm.domain.ach.AchRequest;
import com.palm.domain.ach.BankRelationshipPort;
import com.palm.domain.ach.CashBalancePort;
import com.palm.domain.ach.chain.AchChain;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.policy.Policies;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AuthorizationPort;
import com.palm.domain.port.TransferHistoryPort;
import com.palm.eligibility.service.EligibilityEvaluator.Evaluation;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** Runs the ACH chain against IAM (account, bank link), EsPortfolio (cash) and the order book. */
@Component
public class AchEvaluator {

    private final AchChain chain;
    private final AchEnvironment env;
    private final Clock clock;

    public AchEvaluator(AchChain chain, AccountDataPort accounts, BankRelationshipPort banks, CashBalancePort cash,
                        AchHistoryPort achHistory, TransferHistoryPort transfers, AuthorizationPort authorizations,
                        Policies policies, Clock clock) {
        this.chain = chain;
        this.env = new AchEnvironment(accounts, banks, cash, achHistory, transfers, authorizations, policies);
        this.clock = clock;
    }

    /** Result plus the IRA owner credited with a contribution (deposits into an IRA). */
    public Evaluation evaluate(AchRequest request) {
        EligibilityResult result = chain.evaluate(request, env, clock.instant());
        Long owner = request.isDeposit() ? env.accounts().findAccount(request.accountId())
                .flatMap(a -> a.profile().primaryOwner()).map(AccountOwner::partyId).orElse(null) : null;
        return new Evaluation(result, owner);
    }
}
