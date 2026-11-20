package com.palm.messaging;

/**
 * RabbitMQ topology shared by all services (declared idempotently by each of them).
 *
 * <pre>
 *  palm.commands (direct) --order.submit--> portfolio.orders          (EsPortfolio executes orders)
 *  palm.events   (topic)  --transaction.#-> eligibility.transactions  (EligibilityService updates orders)
 *                         --transaction.settled--> portfolio.rebalance (EsPortfolio drift check)
 *                         --#-------------> alerts.events             (AlertService sees everything)
 *  palm.dlx      (direct) --<queue name>--> <queue name>.dlq          (poison messages after retries)
 * </pre>
 */
public final class Topology {

    private Topology() {
    }

    // exchanges
    public static final String COMMANDS = "palm.commands";
    public static final String EVENTS = "palm.events";
    public static final String DLX = "palm.dlx";

    // queues
    public static final String PORTFOLIO_ORDERS = "portfolio.orders";
    public static final String ELIGIBILITY_TRANSACTIONS = "eligibility.transactions";
    public static final String PORTFOLIO_REBALANCE = "portfolio.rebalance";
    public static final String ALERTS_EVENTS = "alerts.events";

    // routing keys - commands
    public static final String RK_ORDER_SUBMIT = "order.submit";

    // routing keys - events  (<aggregate>.<event>)
    public static final String RK_ORDER_STATUS = "order.status.";               // + lower-case OrderStatus
    public static final String RK_TRANSACTION = "transaction.";                 // + lower-case TransactionStatus
    public static final String RK_TRANSACTION_SETTLED = "transaction.settled";
    public static final String RK_REBALANCE = "portfolio.rebalance.";           // + evaluated | required
    public static final String RK_BANK = "iam.bank-relationship.";              // + lower-case status
    public static final String RK_PROFILE_CHANGED = "iam.profile.changed";
    public static final String RK_ACCOUNT_CONFIG_CHANGED = "iam.account-configuration.changed";
    public static final String RK_MARKET_EOD = "market.eod.published";

    public static String dlq(String queue) {
        return queue + ".dlq";
    }
}
