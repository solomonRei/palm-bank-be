package com.palm.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.messaging.inbox.InboxGuard;
import com.palm.messaging.inbox.InboxRepository;
import com.palm.messaging.outbox.OutboxRelay;
import com.palm.messaging.outbox.OutboxRepository;
import com.palm.messaging.outbox.OutboxWriter;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * Plugged into every service by adding the {@code transactions-messaging} dependency.
 * Registers the outbox/inbox entities, declares the topology and starts the outbox relay.
 * Each service creates the two tables with the SQL in {@code db/messaging/outbox-inbox.sql}.
 */
@AutoConfiguration(before = HibernateJpaAutoConfiguration.class)
@AutoConfigurationPackage(basePackages = "com.palm.messaging")
@EnableScheduling
public class MessagingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    Clock messagingClock() {
        return Clock.systemUTC();
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper mapper) {
        return new Jackson2JsonMessageConverter(mapper);
    }

    @Bean
    OutboxWriter outboxWriter(OutboxRepository repository, ObjectMapper mapper, Clock clock,
                              @Value("${spring.application.name:unknown}") String source) {
        return new OutboxWriter(repository, mapper, clock, source);
    }

    @Bean
    @ConditionalOnProperty(name = "palm.messaging.relay.enabled", havingValue = "true", matchIfMissing = true)
    OutboxRelay outboxRelay(OutboxRepository repository, RabbitTemplate rabbit, PlatformTransactionManager tm, Clock clock) {
        return new OutboxRelay(repository, rabbit, new TransactionTemplate(tm), clock);
    }

    /** Restores the producer's trace (envelope traceId/actor) around every listener invocation. */
    @Bean
    static org.springframework.beans.factory.config.BeanPostProcessor palmTraceListenerAdvice(
            org.springframework.beans.factory.ObjectProvider<ObjectMapper> mapper) {
        return new org.springframework.beans.factory.config.BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                if (bean instanceof org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory f) {
                    org.aopalliance.aop.Advice trace = new com.palm.messaging.trace.TraceListenerAdvice(
                            mapper.getIfAvailable(ObjectMapper::new));
                    org.aopalliance.aop.Advice[] existing = f.getAdviceChain();
                    org.aopalliance.aop.Advice[] chain = new org.aopalliance.aop.Advice[existing == null ? 1 : existing.length + 1];
                    chain[0] = trace;
                    if (existing != null) System.arraycopy(existing, 0, chain, 1, existing.length);
                    f.setAdviceChain(chain);
                }
                return bean;
            }
        };
    }

    @Bean
    InboxGuard inboxGuard(InboxRepository repository, Clock clock) {
        return new InboxGuard(repository, clock);
    }

    /** The whole topology; RabbitAdmin declares it when the first connection opens. */
    @Bean
    Declarables palmTopology() {
        DirectExchange commands = new DirectExchange(Topology.COMMANDS, true, false);
        TopicExchange events = new TopicExchange(Topology.EVENTS, true, false);
        DirectExchange dlx = new DirectExchange(Topology.DLX, true, false);
        List<org.springframework.amqp.core.Declarable> all = new ArrayList<>(List.of(commands, events, dlx));

        Queue orders = queue(Topology.PORTFOLIO_ORDERS, all, dlx);
        all.add(BindingBuilder.bind(orders).to(commands).with(Topology.RK_ORDER_SUBMIT));

        Queue transactions = queue(Topology.ELIGIBILITY_TRANSACTIONS, all, dlx);
        all.add(BindingBuilder.bind(transactions).to(events).with("transaction.#"));

        Queue rebalance = queue(Topology.PORTFOLIO_REBALANCE, all, dlx);
        all.add(BindingBuilder.bind(rebalance).to(events).with(Topology.RK_TRANSACTION_SETTLED));

        Queue alerts = queue(Topology.ALERTS_EVENTS, all, dlx);
        all.add(BindingBuilder.bind(alerts).to(events).with("#"));
        return new Declarables(all);
    }

    private static Queue queue(String name, List<org.springframework.amqp.core.Declarable> all, DirectExchange dlx) {
        Queue dead = QueueBuilder.durable(Topology.dlq(name)).build();
        Queue q = QueueBuilder.durable(name)
                .deadLetterExchange(Topology.DLX)
                .deadLetterRoutingKey(Topology.dlq(name))
                .build();
        Binding deadBinding = BindingBuilder.bind(dead).to(dlx).with(Topology.dlq(name));
        all.add(dead);
        all.add(q);
        all.add(deadBinding);
        return q;
    }
}
