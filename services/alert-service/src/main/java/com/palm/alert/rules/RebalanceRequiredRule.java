package com.palm.alert.rules;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertType;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.RebalanceEvaluated;
import org.springframework.stereotype.Component;

import java.util.List;

/** Drift check found holdings outside the model's tolerance band (5/25 rule). */
@Component
public class RebalanceRequiredRule extends TypedAlertRule<RebalanceEvaluated> {

    public RebalanceRequiredRule(ObjectMapper mapper) {
        super(mapper, RebalanceEvaluated.class, RebalanceEvaluated.TYPE);
    }

    @Override
    protected List<AlertDraft> apply(RebalanceEvaluated r, EventEnvelope event) {
        if (!r.rebalanceRequired()) return List.of();
        String outside = r.drifts() == null ? "" : String.join(", ", r.drifts().stream()
                .filter(RebalanceEvaluated.Drift::outsideBand)
                .map(d -> d.assetCode() + " " + d.actualPct().stripTrailingZeros().toPlainString() + "% vs target "
                        + d.targetPct().stripTrailingZeros().toPlainString() + "%")
                .toList());
        int trades = r.proposal() == null ? 0 : r.proposal().size();
        String max = r.maxAbsoluteDriftPp() == null ? "?" : r.maxAbsoluteDriftPp().stripTrailingZeros().toPlainString();
        return List.of(AlertDraft.forAccount(AlertType.REBALANCE_REQUIRED, r.accountId(), r.trigger(),
                "Portfolio drifted from model '" + r.modelName() + "' (max " + max + " pp): " + outside
                        + "; proposal has " + trades + " trade(s)", event.messageId()));
    }
}
