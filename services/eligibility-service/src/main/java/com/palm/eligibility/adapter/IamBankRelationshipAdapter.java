package com.palm.eligibility.adapter;

import com.palm.domain.ach.BankRelationshipPort;
import com.palm.domain.ach.BankRelationshipSnapshot;
import com.palm.domain.ach.BankRelationshipStatus;
import com.palm.eligibility.client.IamClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Adapter: IAM bank relationship -> domain snapshot. */
@Component
@RequiredArgsConstructor
public class IamBankRelationshipAdapter implements BankRelationshipPort {

    private final IamClient iam;

    @Override
    public Optional<BankRelationshipSnapshot> find(Long id) {
        return iam.findBankRelationship(id).map(b -> new BankRelationshipSnapshot(b.id(), b.accountId(),
                BankRelationshipStatus.valueOf(b.status()), b.ownerNameMatches(), b.bankName(),
                b.accountNumberLast4(), b.approvedAt()));
    }
}
