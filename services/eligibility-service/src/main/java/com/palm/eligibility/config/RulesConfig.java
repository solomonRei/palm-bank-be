package com.palm.eligibility.config;

import com.palm.domain.eligibility.chain.AccountRestrictionsHandler;
import com.palm.domain.eligibility.chain.AccountStatusHandler;
import com.palm.domain.eligibility.chain.AccountsExistHandler;
import com.palm.domain.eligibility.chain.AssetActiveHandler;
import com.palm.domain.eligibility.chain.AssetKnownHandler;
import com.palm.domain.eligibility.chain.BalanceHandler;
import com.palm.domain.eligibility.chain.CustodialAccountHandler;
import com.palm.domain.eligibility.chain.DistinctAccountsHandler;
import com.palm.domain.eligibility.chain.DuplicateTransferHandler;
import com.palm.domain.eligibility.chain.IraRulesHandler;
import com.palm.domain.eligibility.chain.JournalEntitlementHandler;
import com.palm.domain.eligibility.chain.KycVerifiedHandler;
import com.palm.domain.eligibility.chain.PositiveAmountHandler;
import com.palm.domain.eligibility.chain.ReceiverSupportsAssetHandler;
import com.palm.domain.eligibility.chain.RestrictedSecurityHandler;
import com.palm.domain.eligibility.chain.ThirdPartyAuthorizationHandler;
import com.palm.domain.eligibility.chain.ValidationHandler;
import com.palm.domain.eligibility.strategy.AssetStrategyResolver;
import com.palm.domain.eligibility.strategy.CashEligibilityStrategy;
import com.palm.domain.eligibility.strategy.SecurityEligibilityStrategy;
import com.palm.domain.event.TransferEventListener;
import com.palm.domain.event.TransferEventPublisher;
import com.palm.domain.ach.chain.AchChain;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.List;

/**
 * The same Chain of Responsibility as in the monolith, extended with the rules that need IAM data
 * (restrictions, account configuration, KYC, Rule 144, UTMA, IRA, LOA/SLOA). The monolith keeps its shorter chain:
 * the chain is assembled per deployment, handlers do not know about each other.
 */
@Configuration
public class RulesConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    ValidationHandler validationChain() {
        ValidationHandler head = new AccountsExistHandler();
        head.linkWith(new DistinctAccountsHandler())
                .linkWith(new AccountStatusHandler())
                .linkWith(new AccountRestrictionsHandler())
                .linkWith(new JournalEntitlementHandler())
                .linkWith(new KycVerifiedHandler())
                .linkWith(new PositiveAmountHandler())
                .linkWith(new AssetKnownHandler())
                .linkWith(new AssetActiveHandler())
                .linkWith(new RestrictedSecurityHandler())
                .linkWith(new ReceiverSupportsAssetHandler())
                .linkWith(new BalanceHandler())
                .linkWith(new DuplicateTransferHandler())
                .linkWith(new CustodialAccountHandler())
                .linkWith(new IraRulesHandler())
                .linkWith(new ThirdPartyAuthorizationHandler());
        return head;
    }

    /** ACH rules: a separate chain over the same generic handler base. */
    @Bean
    AchChain achChain(@Value("${app.rules-version}") String rulesVersion) {
        return new AchChain(rulesVersion);
    }

    @Bean
    AssetStrategyResolver assetStrategyResolver() {
        return new AssetStrategyResolver(List.of(new CashEligibilityStrategy(), new SecurityEligibilityStrategy()));
    }

    @Bean
    TransferEventPublisher transferEventPublisher(List<TransferEventListener> listeners) {
        TransferEventPublisher publisher = new TransferEventPublisher();
        listeners.forEach(publisher::subscribe);
        return publisher;
    }
}
