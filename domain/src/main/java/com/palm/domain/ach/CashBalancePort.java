package com.palm.domain.ach;

/** Port: cash and withdrawable amount of an account (EsPortfolio). */
public interface CashBalancePort {

    CashBalance balance(Long accountId, String currency);
}
