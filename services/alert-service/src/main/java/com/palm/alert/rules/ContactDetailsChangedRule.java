package com.palm.alert.rules;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertType;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.ProfileChanged;
import org.springframework.stereotype.Component;

import java.util.List;

/** Contact details changed in IAM (account-takeover signal) -> security alert to the party. */
@Component
public class ContactDetailsChangedRule extends TypedAlertRule<ProfileChanged> {

    public ContactDetailsChangedRule(ObjectMapper mapper) {
        super(mapper, ProfileChanged.class, ProfileChanged.TYPE);
    }

    @Override
    protected List<AlertDraft> apply(ProfileChanged p, EventEnvelope event) {
        String fields = p.changedFields() == null || p.changedFields().isEmpty() ? "profile" : String.join(", ", p.changedFields());
        return List.of(AlertDraft.forParty(AlertType.CONTACT_DETAILS_CHANGED, p.partyId(),
                "Your " + fields + " changed. If you did not make this change, contact support.", event.messageId()));
    }
}
