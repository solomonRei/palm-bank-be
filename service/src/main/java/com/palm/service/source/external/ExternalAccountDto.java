package com.palm.service.source.external;

import java.util.List;

/**
 * Account record as delivered by a fictional external core system. Its shape deliberately differs
 * from the domain model: string reference "EXT-0000001", product codes CUR/BRK/CST,
 * states OPEN/BLOCKED/TERMINATED, lower-case currency, string amounts.
 */
public record ExternalAccountDto(String accountRef,
                                 String holderAlias,
                                 String productCode,
                                 String state,
                                 String ccy,
                                 List<ExternalHoldingDto> holdings) {
}
