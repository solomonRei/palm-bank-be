package com.palm.service.mappers;

import com.palm.domain.model.Account;
import com.palm.domain.model.Position;
import com.palm.domain.port.AccountSnapshot;
import com.palm.persistence.model.AccountEntity;
import com.palm.persistence.model.PositionEntity;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class AccountMapper {

    public Account toModel(AccountEntity entity) {
        return Account.builder()
                .id(entity.getId())
                .accountNum(entity.getAccountNum())
                .ownerAlias(entity.getOwnerAlias())
                .type(entity.getType())
                .status(entity.getStatus())
                .settlementCurrency(entity.getSettlementCurrency())
                .positions(entity.getPositions().stream().map(this::toModel).toList())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    public List<Account> toModel(List<AccountEntity> entities) {
        return entities.stream().map(this::toModel).toList();
    }

    public Position toModel(PositionEntity p) {
        return new Position(p.getAsset().getCode(), p.getAsset().getType(), p.getQuantity());
    }

    public AccountSnapshot toSnapshot(AccountEntity entity) {
        Map<String, BigDecimal> holdings = new LinkedHashMap<>();
        entity.getPositions().forEach(p -> holdings.put(p.getAsset().getCode(), p.getQuantity()));
        return new AccountSnapshot(entity.getId(), entity.getOwnerAlias(), entity.getType(), entity.getStatus(),
                entity.getSettlementCurrency(), holdings);
    }
}
