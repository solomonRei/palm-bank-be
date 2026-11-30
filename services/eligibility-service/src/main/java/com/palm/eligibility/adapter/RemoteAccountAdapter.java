package com.palm.eligibility.adapter;

import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;
import com.palm.domain.model.RegistrationType;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AccountProfile;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.port.MoneyMovementSettings;
import com.palm.eligibility.client.dto.IamDtos.Configuration;
import com.palm.eligibility.client.IamClient;
import com.palm.eligibility.client.PortfolioClient;
import com.palm.eligibility.client.dto.IamDtos.AccountInfo;
import com.palm.eligibility.client.dto.IamDtos.Owner;
import com.palm.eligibility.client.dto.IamDtos.Restriction;
import com.palm.eligibility.client.dto.PortfolioDtos.Position;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * PATTERN: Adapter (structural).
 * <p>
 * Adapts two remote services to the domain {@link AccountDataPort}: the account, its owners and
 * restrictions come from IAM, the holdings from EsPortfolio. The rule engine sees one
 * {@link AccountSnapshot} and does not know that the data lives in two services.
 */
@Component
@RequiredArgsConstructor
public class RemoteAccountAdapter implements AccountDataPort {

    private final IamClient iam;
    private final PortfolioClient portfolio;

    @Override
    public Optional<AccountSnapshot> findAccount(Long accountId) {
        return iam.findAccount(accountId).map(info -> toSnapshot(info, portfolio.positions(accountId)));
    }

    static AccountSnapshot toSnapshot(AccountInfo info, List<Position> positions) {
        List<Owner> owners = info.owners() == null ? List.of() : info.owners();
        List<AccountOwner> domainOwners = owners.stream()
                .map(o -> new AccountOwner(o.partyId(), o.alias(), o.role(), o.dateOfBirth(), "VERIFIED".equals(o.kycStatus())))
                .toList();
        List<Restriction> restrictions = info.restrictions() == null ? List.of() : info.restrictions();
        AccountProfile profile = new AccountProfile(RegistrationType.valueOf(info.registrationType()), domainOwners,
                restrictions.stream().map(Restriction::code).collect(Collectors.toSet()), info.openedAt(),
                settings(info.configuration()));
        Map<String, BigDecimal> holdings = positions.stream()
                .collect(Collectors.toMap(Position::assetCode, Position::quantity, BigDecimal::add));
        String alias = profile.primaryOwner().map(AccountOwner::alias).orElse(info.accountNum());
        return new AccountSnapshot(info.id(), alias, AccountType.valueOf(info.accountType()),
                AccountStatus.valueOf(info.status()), info.settlementCurrency(), holdings, profile);
    }

    static MoneyMovementSettings settings(Configuration c) {
        return c == null ? MoneyMovementSettings.DEFAULTS : new MoneyMovementSettings(c.achDepositEnabled(),
                c.achWithdrawalEnabled(), c.journalsInEnabled(), c.journalsOutEnabled(),
                c.securitiesTransferOutEnabled(), c.thirdPartyTransfersEnabled(), c.transfersSuspended());
    }

    @Override
    public String sourceName() {
        return "iam+es-portfolio";
    }
}
