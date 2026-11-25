package com.palm.iam.web.dto;

import com.palm.iam.model.BankAccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateBankRelationshipRequest(
        @NotBlank @Size(max = 255) String accountOwnerName,
        @NotBlank @Size(max = 255) String bankName,
        @NotBlank String routingNumber,
        @NotBlank @Pattern(regexp = "\\d{4,17}", message = "must be 4 to 17 digits") String accountNumber,
        @NotNull BankAccountType bankAccountType,
        @Size(max = 128) String nickname) {

    @Override
    public String toString() {   // never log the full account number
        return "CreateBankRelationshipRequest[bankName=" + bankName + ", routingNumber=" + routingNumber + "]";
    }
}
