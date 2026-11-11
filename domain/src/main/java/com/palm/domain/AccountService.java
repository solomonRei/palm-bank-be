package com.palm.domain;

import com.palm.domain.model.Account;
import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetStatus;
import com.palm.domain.model.request.AccountRequest;

import java.math.BigDecimal;
import java.util.List;

public interface AccountService {

    List<Account> getAccounts();

    Account getAccount(Long accountId);

    Account createAccount(AccountRequest request);

    /** Sets the test quantity of an asset on an account (creates the position if needed). */
    Account setPosition(Long accountId, String assetCode, BigDecimal quantity);

    Account changeStatus(Long accountId, AccountStatus status);

    List<Asset> getAssets();

    /** Suspends or re-activates an asset (trading halt demo). */
    Asset changeAssetStatus(String assetCode, AssetStatus status);
}
