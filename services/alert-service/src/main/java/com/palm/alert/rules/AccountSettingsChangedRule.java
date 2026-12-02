package com.palm.alert.rules;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertType;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.AccountConfigurationChanged;
import org.springframework.stereotype.Component;

import java.util.List;

/** Money-movement settings of an account changed by an administrator. */
@Component
public class AccountSettingsChangedRule extends TypedAlertRule<AccountConfigurationChanged> {

    public AccountSettingsChangedRule(ObjectMapper mapper) {
        super(mapper, AccountConfigurationChanged.class, AccountConfigurationChanged.TYPE);
    }

    @Override
    protected List<AlertDraft> apply(AccountConfigurationChanged c, EventEnvelope event) {
        String fields = c.changedFields() == null ? "" : String.join(", ", c.changedFields());
        return List.of(AlertDraft.forAccount(AlertType.ACCOUNT_SETTINGS_CHANGED, c.accountId(), null,
                "Settings changed by " + c.changedBy() + ": " + fields, event.messageId()));
    }
}
