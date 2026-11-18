package com.palm.service.source;

import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountSnapshot;
import com.palm.persistence.repository.AccountRepository;
import com.palm.service.mappers.AccountMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * PATTERN: Adapter (structural) - adapts the JPA repository + entities to {@link AccountDataPort}.
 * Also used directly (without the metrics decorator) by the execution service, because settlement
 * must always re-validate against the authoritative database inside its transaction.
 */
@Component
@RequiredArgsConstructor
public class DatabaseAccountAdapter implements AccountDataPort {

    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;

    @Override
    public Optional<AccountSnapshot> findAccount(Long accountId) {
        return accountRepository.findWithPositionsById(accountId).map(accountMapper::toSnapshot);
    }

    @Override
    public String sourceName() {
        return "database";
    }
}
