package com.palm.service.config;

import com.palm.domain.eligibility.chain.AccountStatusHandler;
import com.palm.domain.eligibility.chain.AccountsExistHandler;
import com.palm.domain.eligibility.chain.AssetActiveHandler;
import com.palm.domain.eligibility.chain.AssetKnownHandler;
import com.palm.domain.eligibility.chain.BalanceHandler;
import com.palm.domain.eligibility.chain.DistinctAccountsHandler;
import com.palm.domain.eligibility.chain.DuplicateTransferHandler;
import com.palm.domain.eligibility.chain.PositiveAmountHandler;
import com.palm.domain.eligibility.chain.ReceiverSupportsAssetHandler;
import com.palm.domain.eligibility.chain.ValidationHandler;
import com.palm.domain.eligibility.strategy.AssetStrategyResolver;
import com.palm.domain.eligibility.strategy.CashEligibilityStrategy;
import com.palm.domain.eligibility.strategy.SecurityEligibilityStrategy;
import com.palm.domain.event.TransferEventListener;
import com.palm.domain.event.TransferEventPublisher;
import com.palm.service.workflow.CashWorkflowCreator;
import com.palm.service.workflow.SecurityWorkflowCreator;
import com.palm.service.workflow.WorkflowCreatorRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.List;

/** Explicit wiring of the pattern participants, so the structure is visible in one place. */
@Configuration
public class PatternConfig {

    @Bean
    @ConditionalOnMissingBean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * Chain of Responsibility configuration. Order matters: data-loading handlers that may STOP
     * the chain come before the rules that depend on that data. Add a rule = add a link here.
     */
    @Bean
    public ValidationHandler validationChain() {
        ValidationHandler head = new AccountsExistHandler();
        head.linkWith(new DistinctAccountsHandler())
                .linkWith(new AccountStatusHandler())
                .linkWith(new PositiveAmountHandler())
                .linkWith(new AssetKnownHandler())
                .linkWith(new AssetActiveHandler())
                .linkWith(new ReceiverSupportsAssetHandler())
                .linkWith(new BalanceHandler())
                .linkWith(new DuplicateTransferHandler());
        return head;
    }

    /** Strategy selection component with the two concrete strategies. */
    @Bean
    public AssetStrategyResolver assetStrategyResolver() {
        return new AssetStrategyResolver(List.of(new CashEligibilityStrategy(), new SecurityEligibilityStrategy()));
    }

    /** Factory Method creators registered per asset type. */
    @Bean
    public WorkflowCreatorRegistry workflowCreatorRegistry() {
        return new WorkflowCreatorRegistry(List.of(new CashWorkflowCreator(), new SecurityWorkflowCreator()));
    }

    /** Observer subject; every TransferEventListener bean is subscribed here (explicit subscription). */
    @Bean
    public TransferEventPublisher transferEventPublisher(List<TransferEventListener> listeners) {
        TransferEventPublisher publisher = new TransferEventPublisher();
        listeners.forEach(publisher::subscribe);
        return publisher;
    }
}
