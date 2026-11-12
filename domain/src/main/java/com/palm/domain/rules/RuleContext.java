package com.palm.domain.rules;

import com.palm.domain.eligibility.EligibilityResult;

/** What every rule chain context offers its handlers: the result being built and a stop signal. */
public interface RuleContext {

    EligibilityResult.Builder result();

    /** Stops the chain; later handlers would depend on data that is missing. */
    void stop(String rule);

    boolean isStopped();
}
