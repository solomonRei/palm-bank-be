package com.palm.eligibility.adapter;

import com.palm.domain.ach.CashBalance;
import com.palm.domain.ach.CashBalancePort;
import com.palm.eligibility.client.PortfolioClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Adapter: EsPortfolio cash view -> domain cash balance (on hold = cash - withdrawable). */
@Component
@RequiredArgsConstructor
public class PortfolioCashAdapter implements CashBalancePort {

    private final PortfolioClient portfolio;

    @Override
    public CashBalance balance(Long accountId, String currency) {
        return portfolio.cash(accountId).stream()
                .filter(c -> currency.equals(c.currency()))
                .findFirst()
                .map(c -> new CashBalance(currency, c.cash(), c.withdrawable(),
                        c.cash().subtract(c.withdrawable()).max(BigDecimal.ZERO)))
                .orElse(CashBalance.empty(currency));
    }
}
