package com.palm.eligibility.adapter;

import com.palm.domain.port.AuthorizationPort;
import com.palm.domain.port.AuthorizationType;
import com.palm.domain.port.TransferAuthorization;
import com.palm.eligibility.client.IamClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/** Adapter: authorization documents on file in IAM as the domain {@link AuthorizationPort}. */
@Component
@RequiredArgsConstructor
public class IamAuthorizationAdapter implements AuthorizationPort {

    private final IamClient iam;

    @Override
    public List<TransferAuthorization> findActive(Long accountId, Instant at) {
        return iam.activeAuthorizations(accountId, at).stream()
                .map(a -> new TransferAuthorization(a.id(), AuthorizationType.valueOf(a.type()), a.accountId(),
                        a.payeeAccountId(), a.assetCode(), a.maxAmount(), a.signedByAllOwners(), a.medallionGuaranteed()))
                .toList();
    }
}
