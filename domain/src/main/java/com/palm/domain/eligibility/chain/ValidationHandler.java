package com.palm.domain.eligibility.chain;

import com.palm.domain.rules.RuleHandler;

/**
 * PATTERN: Chain of Responsibility (behavioral).
 * <p>
 * Handler of the account-to-account chain (journals): each subclass checks one general rule.
 * The mechanics (linking, template method, stop policy) live in {@link RuleHandler}.
 */
public abstract class ValidationHandler extends RuleHandler<ValidationContext> {
}
