package com.palm.iam.web.dto;

import com.palm.iam.model.AccountType;
import com.palm.iam.model.OwnerRole;
import com.palm.iam.model.RegistrationType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateAccountRequest(@Size(max = 32) String accountNum,
                                   @NotNull AccountType accountType,
                                   @NotNull RegistrationType registrationType,
                                   @NotNull @Pattern(regexp = "[A-Z]{3}") String settlementCurrency,
                                   @NotEmpty List<@Valid OwnerRequest> owners) {

    public record OwnerRequest(@NotNull Long partyId, @NotNull OwnerRole role) {
    }
}
