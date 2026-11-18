package com.palm.service;

import com.palm.common.exceptions.AccountException;
import com.palm.common.exceptions.BusinessException;
import com.palm.common.exceptions.ErrorCode;
import com.palm.common.utils.AccountUtils;
import com.palm.domain.AccountService;
import com.palm.domain.model.Account;
import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetStatus;
import com.palm.domain.model.request.AccountRequest;
import com.palm.persistence.model.AccountEntity;
import com.palm.persistence.model.AssetEntity;
import com.palm.persistence.repository.AccountRepository;
import com.palm.persistence.repository.AssetRepository;
import com.palm.service.mappers.AccountMapper;
import com.palm.service.mappers.AssetMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    private final AccountRepository accountRepository;
    private final AssetRepository assetRepository;
    private final AccountMapper accountMapper;
    private final AssetMapper assetMapper;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<Account> getAccounts() {
        return accountMapper.toModel(accountRepository.findAllWithPositions());
    }

    @Override
    @Transactional(readOnly = true)
    public Account getAccount(Long accountId) {
        return accountMapper.toModel(load(accountId));
    }

    @Override
    @Transactional
    public Account createAccount(AccountRequest request) {
        log.info("Creating test account for alias {}", request.ownerAlias());
        AccountEntity account = new AccountEntity();
        String accountNum;
        do {
            accountNum = AccountUtils.generateAccountNum();
        } while (accountRepository.existsByAccountNum(accountNum));
        account.setAccountNum(accountNum);
        account.setOwnerAlias(request.ownerAlias());
        account.setType(request.type());
        account.setStatus(AccountStatus.ACTIVE);
        account.setSettlementCurrency(request.settlementCurrency());
        Instant now = clock.instant();
        account.setCreatedAt(now);
        account.setUpdatedAt(now);
        return accountMapper.toModel(accountRepository.save(account));
    }

    @Override
    @Transactional
    public Account setPosition(Long accountId, String assetCode, BigDecimal quantity) {
        AccountEntity account = load(accountId);
        AssetEntity asset = assetRepository.findById(assetCode)
                .orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND, "Asset '" + assetCode + "' not found"));
        if (quantity.signum() < 0 || quantity.stripTrailingZeros().scale() > asset.getQuantityScale()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Quantity for " + assetCode
                    + " must be non-negative with at most " + asset.getQuantityScale() + " decimal places");
        }
        account.findPosition(assetCode).ifPresentOrElse(
                p -> p.setQuantity(quantity),
                () -> account.addPosition(asset, quantity));
        account.setUpdatedAt(clock.instant());
        return accountMapper.toModel(accountRepository.saveAndFlush(account));
    }

    @Override
    @Transactional
    public Account changeStatus(Long accountId, AccountStatus status) {
        AccountEntity account = load(accountId);
        account.setStatus(status);
        account.setUpdatedAt(clock.instant());
        return accountMapper.toModel(accountRepository.saveAndFlush(account));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Asset> getAssets() {
        return assetRepository.findAllByOrderByTypeAscCodeAsc().stream().map(assetMapper::toModel).toList();
    }

    @Override
    @Transactional
    public Asset changeAssetStatus(String assetCode, AssetStatus status) {
        AssetEntity asset = assetRepository.findById(assetCode)
                .orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND, "Asset '" + assetCode + "' not found"));
        asset.setStatus(status);
        log.info("Asset {} is now {}", assetCode, status);
        return assetMapper.toModel(assetRepository.save(asset));
    }

    private AccountEntity load(Long accountId) {
        return accountRepository.findWithPositionsById(accountId)
                .orElseThrow(() -> new AccountException(ErrorCode.ACCOUNT_NOT_FOUND, "Account " + accountId + " not found"));
    }
}
