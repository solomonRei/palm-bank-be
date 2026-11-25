package com.palm.iam.web.dto;

import com.palm.iam.model.AccountStatus;
import com.palm.iam.model.AccountType;
import com.palm.iam.model.RegistrationType;

import java.time.LocalDate;
import java.util.List;

public record AccountInfo(Long id, String accountNum, AccountType accountType, RegistrationType registrationType,
                          AccountStatus status, String settlementCurrency, LocalDate openedAt,
                          List<OwnerInfo> owners, List<RestrictionInfo> restrictions,
                          AccountConfigurationInfo configuration, String advisor) {
}
