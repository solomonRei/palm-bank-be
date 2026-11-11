package com.palm.domain.port;

import java.math.BigDecimal;

/**
 * Active authorization document as seen by eligibility rules.
 *
 * @param payeeAccountId null for IRA_DISTRIBUTION_FORM
 * @param assetCode      null = any asset
 * @param maxAmount      per-transfer limit in asset units, null = unlimited
 */
public record TransferAuthorization(Long id,
                                    AuthorizationType type,
                                    Long accountId,
                                    Long payeeAccountId,
                                    String assetCode,
                                    BigDecimal maxAmount,
                                    boolean signedByAllOwners,
                                    boolean medallionGuaranteed) {

    public boolean covers(Long payee, String asset, BigDecimal quantity) {
        return payee != null && payee.equals(payeeAccountId)
                && (assetCode == null || assetCode.equals(asset))
                && (maxAmount == null || maxAmount.compareTo(quantity) >= 0);
    }
}
