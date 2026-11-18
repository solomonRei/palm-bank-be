package com.palm.service;

import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;
import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetStatus;
import com.palm.domain.model.AssetType;
import com.palm.domain.model.SettlementReceipt;
import com.palm.domain.model.TransferRequest;
import com.palm.persistence.model.AccountEntity;
import com.palm.persistence.model.AssetEntity;
import com.palm.persistence.model.PositionEntity;
import com.palm.service.workflow.CashProcessor;
import com.palm.service.workflow.CashWorkflowCreator;
import com.palm.service.workflow.SecurityProcessor;
import com.palm.service.workflow.SecurityWorkflowCreator;
import com.palm.service.workflow.SettlementContext;
import com.palm.service.workflow.TransferWorkflowCreator;
import com.palm.service.workflow.WorkflowCreatorRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Factory Method pattern. */
class WorkflowFactoryMethodTest {

    private final WorkflowCreatorRegistry registry =
            new WorkflowCreatorRegistry(List.of(new CashWorkflowCreator(), new SecurityWorkflowCreator()));

    @Test
    void eachCreatorProducesItsOwnProcessor() {
        assertThat(registry.forType(AssetType.CASH).newProcessor()).isInstanceOf(CashProcessor.class);
        assertThat(registry.forType(AssetType.SECURITY).newProcessor()).isInstanceOf(SecurityProcessor.class);
    }

    @Test
    void cashWorkflowMovesMoneyAndCreatesReceiverPosition() {
        AssetEntity usd = asset("USD", AssetType.CASH);
        AccountEntity sender = account(1L);
        PositionEntity senderPos = sender.addPosition(usd, new BigDecimal("700.00"));
        AccountEntity receiver = account(2L);
        Asset asset = new Asset("USD", AssetType.CASH, "USD", "USD", 2, AssetStatus.ACTIVE);

        SettlementReceipt receipt = registry.forType(AssetType.CASH).execute(new SettlementContext(
                request(1L, 2L, "USD", "500"), asset, usd, senderPos, receiver, null));

        assertThat(receipt.processor()).isEqualTo("CashProcessor");
        assertThat(senderPos.getQuantity()).isEqualByComparingTo("200");
        assertThat(receiver.findPosition("USD").orElseThrow().getQuantity()).isEqualByComparingTo("500");
        assertThat(receipt.note()).startsWith("CASH_MOVEMENT 500.00 USD");
    }

    @Test
    void securityWorkflowDeliversWholeUnits() {
        AssetEntity acme = asset("EDU-ACME", AssetType.SECURITY);
        AccountEntity sender = account(3L);
        PositionEntity senderPos = sender.addPosition(acme, new BigDecimal("120"));
        AccountEntity receiver = account(4L);
        PositionEntity receiverPos = receiver.addPosition(acme, new BigDecimal("5"));
        Asset asset = new Asset("EDU-ACME", AssetType.SECURITY, "Acme", "USD", 0, AssetStatus.ACTIVE);

        SettlementReceipt receipt = registry.forType(AssetType.SECURITY).execute(new SettlementContext(
                request(3L, 4L, "EDU-ACME", "10"), asset, acme, senderPos, receiver, receiverPos));

        assertThat(receipt.processor()).isEqualTo("SecurityProcessor");
        assertThat(senderPos.getQuantity()).isEqualByComparingTo("110");
        assertThat(receiverPos.getQuantity()).isEqualByComparingTo("15");
    }

    @Test
    void creatorRefusesForeignAssetType() {
        AssetEntity acme = asset("EDU-ACME", AssetType.SECURITY);
        AccountEntity sender = account(3L);
        PositionEntity pos = sender.addPosition(acme, BigDecimal.TEN);
        TransferWorkflowCreator cashCreator = registry.forType(AssetType.CASH);
        Asset asset = new Asset("EDU-ACME", AssetType.SECURITY, "Acme", "USD", 0, AssetStatus.ACTIVE);
        assertThatThrownBy(() -> cashCreator.execute(new SettlementContext(request(3L, 4L, "EDU-ACME", "1"),
                asset, acme, pos, account(4L), null))).isInstanceOf(IllegalArgumentException.class);
    }

    private static TransferRequest request(long from, long to, String asset, String qty) {
        return TransferRequest.draft(from, to, asset, new BigDecimal(qty), Instant.now());
    }

    private static AssetEntity asset(String code, AssetType type) {
        AssetEntity a = new AssetEntity();
        a.setCode(code);
        a.setType(type);
        a.setCurrency("USD");
        a.setQuantityScale(type == AssetType.CASH ? 2 : 0);
        return a;
    }

    private static AccountEntity account(long id) {
        AccountEntity a = new AccountEntity();
        a.setId(id);
        a.setType(AccountType.BROKERAGE);
        a.setStatus(AccountStatus.ACTIVE);
        a.setSettlementCurrency("USD");
        return a;
    }
}
