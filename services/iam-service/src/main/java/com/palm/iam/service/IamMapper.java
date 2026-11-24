package com.palm.iam.service;

import java.time.Clock;
import com.palm.iam.repository.PartyRepository;
import com.palm.iam.entity.AccountConfigurationEntity;
import com.palm.iam.entity.AccountEntity;
import com.palm.iam.entity.BankRelationshipEntity;
import com.palm.iam.entity.PartyProfileEntity;
import com.palm.iam.repository.AccountConfigurationRepository;
import com.palm.iam.web.dto.AccountConfigurationInfo;
import com.palm.iam.web.dto.AccountConfigurationResponse;
import com.palm.iam.web.dto.BankRelationshipResponse;
import com.palm.iam.web.dto.ProfileResponse;
import com.palm.iam.entity.AuthorizationEntity;
import com.palm.iam.entity.PartyEntity;
import com.palm.iam.entity.UserEntity;
import com.palm.iam.web.dto.AccountInfo;
import com.palm.iam.web.dto.AuthorizationResponse;
import com.palm.iam.web.dto.OwnerInfo;
import com.palm.iam.web.dto.PartyResponse;
import com.palm.iam.web.dto.RestrictionInfo;
import com.palm.iam.web.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Entity → API DTO. Called inside service transactions, so lazy associations are available. */
@Component
@RequiredArgsConstructor
public class IamMapper {

    private final AccountConfigurationRepository configurations;
    private final PartyRepository parties;
    private final Clock clock;

    public AccountInfo toInfo(AccountEntity a) {
        return new AccountInfo(a.getId(), a.getAccountNum(), a.getAccountType(), a.getRegistrationType(),
                a.getStatus(), a.getSettlementCurrency(), a.getOpenedAt(),
                a.getOwners().stream().map(o -> {
                    PartyEntity p = o.getParty();
                    return new OwnerInfo(p.getId(), p.getAlias(), p.getPartyType(), o.getRole(),
                            p.getDateOfBirth(), p.getKycStatus());
                }).toList(),
                a.getRestrictions().stream()
                        .map(r -> new RestrictionInfo(r.getCode(), r.getReason(), r.getSince()))
                        .toList(),
                configurations.findById(a.getId()).map(IamMapper::toInfo)
                        .orElseGet(AccountConfigurationInfo::defaults),
                a.getAdvisor());
    }

    private static AccountConfigurationInfo toInfo(AccountConfigurationEntity c) {
        return new AccountConfigurationInfo(c.isAchDepositEnabled(), c.isAchWithdrawalEnabled(),
                c.isJournalsInEnabled(), c.isJournalsOutEnabled(), c.isSecuritiesTransferOutEnabled(),
                c.isThirdPartyTransfersEnabled(), c.isTransfersSuspended());
    }

    public AccountConfigurationResponse toResponse(AccountConfigurationEntity c) {
        return new AccountConfigurationResponse(c.getAccountId(), c.isAchDepositEnabled(), c.isAchWithdrawalEnabled(),
                c.isJournalsInEnabled(), c.isJournalsOutEnabled(), c.isSecuritiesTransferOutEnabled(),
                c.isThirdPartyTransfersEnabled(), c.isTransfersSuspended(), c.getUpdatedBy(), c.getUpdatedAt());
    }

    /** The full bank account number is deliberately not mapped: only its last 4 digits leave the service. */
    public BankRelationshipResponse toResponse(BankRelationshipEntity b) {
        return new BankRelationshipResponse(b.getId(), b.getAccountId(), b.getStatus(), b.getAccountOwnerName(),
                b.isOwnerNameMatches(), b.getBankName(), b.getRoutingNumber(), b.getAccountNumberLast4(),
                b.getBankAccountType(), b.getNickname(), b.getCreatedAt(), b.getApprovedAt(),
                b.getVerificationAttempts());
    }

    public ProfileResponse toResponse(PartyProfileEntity p) {
        return new ProfileResponse(p.getPartyId(), p.getGivenName(), p.getFamilyName(), p.getEmail(), p.getPhone(),
                new ProfileResponse.Address(p.getStreet(), p.getCity(), p.getState(), p.getPostalCode(), p.getCountry()),
                p.getTaxIdType(), p.getTaxIdLast4(), p.getCitizenship(), p.getTaxResidency(), p.getEmploymentStatus(),
                p.getRiskTolerance(), p.getInvestmentObjective(),
                new ProfileResponse.NotificationPreferences(List.copyOf(p.getNotificationChannels()),
                        List.copyOf(p.getMutedAlertTypes())),
                p.getUpdatedAt());
    }

    public PartyResponse toResponse(PartyEntity p) {
        return new PartyResponse(p.getId(), p.getAlias(), p.getPartyType(), p.getDateOfBirth(), p.getKycStatus());
    }

    public AuthorizationResponse toResponse(AuthorizationEntity a) {
        return new AuthorizationResponse(a.getId(), a.getAccountId(), a.getType(), a.getPayeeAccountId(),
                a.getAssetCode(), a.getMaxAmount(), a.getValidFrom(), a.getValidUntil(), a.effectiveStatus(clock.instant()),
                a.isSignedByAllOwners(), a.isMedallionGuaranteed(), a.getConsumedByTransferRef(), a.getCreatedAt(),
                a.getUploadedBy(), a.getReviewedBy(), a.getReviewedAt(), a.getReviewNote());
    }

    public UserResponse toResponse(UserEntity u) {
        String alias = u.getPartyId() == null ? null : parties.findById(u.getPartyId()).map(PartyEntity::getAlias).orElse(null);
        return new UserResponse(u.getUsername(), u.getDisplayName(), u.getRoles().stream().sorted().toList(), u.isActive(),
                u.getSupervisor(), u.getPartyId(), alias);
    }
}
