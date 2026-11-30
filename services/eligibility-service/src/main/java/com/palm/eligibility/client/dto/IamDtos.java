package com.palm.eligibility.client.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Wire contracts of the IAM service (docs/microservices.md). Unknown JSON fields are ignored. */
public final class IamDtos {

    private IamDtos() {
    }

    public record AccountInfo(Long id, String accountNum, String accountType, String registrationType,
                              String status, String settlementCurrency, LocalDate openedAt,
                              List<Owner> owners, List<Restriction> restrictions, Configuration configuration) {
    }

    /** Money-movement switches of the account (absent = IAM default, everything allowed). */
    public record Configuration(boolean achDepositEnabled, boolean achWithdrawalEnabled, boolean journalsInEnabled,
                                boolean journalsOutEnabled, boolean securitiesTransferOutEnabled,
                                boolean thirdPartyTransfersEnabled, boolean transfersSuspended) {
    }

    /** Linked bank account; the full account number never leaves IAM. */
    public record BankRelationship(Long id, Long accountId, String status, String accountOwnerName,
                                   boolean ownerNameMatches, String bankName, String routingNumber,
                                   String accountNumberLast4, String bankAccountType, String nickname,
                                   Instant createdAt, Instant approvedAt) {
    }

    public record Owner(Long partyId, String alias, String partyType, String role, LocalDate dateOfBirth,
                        String kycStatus) {
    }

    public record Restriction(String code, String reason, Instant since) {
    }

    public record Authorization(Long id, Long accountId, String type, Long payeeAccountId, String assetCode,
                                BigDecimal maxAmount, Instant validFrom, Instant validUntil, String status,
                                boolean signedByAllOwners, boolean medallionGuaranteed, String consumedByTransferRef,
                                String uploadedBy) {
    }

    /** roles: HO (Home Office), FA (Financial Advisor), CLIENT. */
    public record User(String username, String displayName, List<String> roles, boolean active, String supervisor,
                       Long partyId) {
        public boolean has(String role) {
            return active && roles != null && roles.contains(role);
        }
    }

    public record TransferRefBody(String transferRef) {
    }
}
