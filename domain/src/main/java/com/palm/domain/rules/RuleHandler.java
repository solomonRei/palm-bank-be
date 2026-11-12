package com.palm.domain.rules;

/**
 * PATTERN: Chain of Responsibility (behavioral) - generic base.
 * <p>
 * One handler checks one rule and decides whether the chain continues. The same base serves the
 * account-to-account chain ({@code ValidationHandler}) and the ACH chain ({@code AchHandler});
 * chains differ only in the context they work on.
 * <p>
 * Policy: independent errors are all collected (CONTINUE after a reason); STOP only when later
 * rules would need data that is missing (account not found, unknown asset, unknown bank link).
 *
 * @param <C> context type of the chain
 */
public abstract class RuleHandler<C extends RuleContext> {

    public enum Outcome { CONTINUE, STOP }

    private RuleHandler<C> next;

    /** Links the next handler and returns it, allowing fluent chain configuration. */
    public RuleHandler<C> linkWith(RuleHandler<C> next) {
        this.next = next;
        return next;
    }

    /** Template method: record the rule, run it, continue or stop. */
    public final void handle(C ctx) {
        ctx.result().addCheckedRule(name());
        if (check(ctx) == Outcome.STOP) {
            ctx.stop(name());
            return;
        }
        if (next != null) {
            next.handle(ctx);
        }
    }

    protected abstract Outcome check(C ctx);

    public abstract String name();

    public RuleHandler<C> next() {
        return next;
    }
}
