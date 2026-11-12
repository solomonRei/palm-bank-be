package com.palm.domain;

import com.palm.domain.model.TransferRequest;
import com.palm.domain.model.TransferStatus;
import com.palm.domain.model.TransferTemplate;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Prototype pattern. */
class TransferTemplatePrototypeTest {

    private final TransferTemplate original = new TransferTemplate(10L, "Monthly", 3L, null, "USD",
            new BigDecimal("250.00"), List.of("Educational payout", "Ref TPL-1"));

    @Test
    void copyIsIndependentFromOriginalAndPreviousRequests() {
        TransferTemplate copyForB = original.copy().withReceiver(2L).addInstruction("for B");
        TransferRequest first = copyForB.toTransferRequest(Instant.now());

        TransferTemplate copyForD = original.copy().withReceiver(4L).withQuantity(new BigDecimal("100"));
        TransferRequest second = copyForD.toTransferRequest(Instant.now());

        // original unchanged
        assertThat(original.getToAccountId()).isNull();
        assertThat(original.getQuantity()).isEqualByComparingTo("250.00");
        assertThat(original.getInstructions()).containsExactly("Educational payout", "Ref TPL-1");
        // previous request unchanged by the second copy
        assertThat(first.getToAccountId()).isEqualTo(2L);
        assertThat(first.getQuantity()).isEqualByComparingTo("250.00");
        assertThat(first.getInstructions()).containsExactly("Educational payout", "Ref TPL-1", "for B");
        assertThat(second.getToAccountId()).isEqualTo(4L);
        assertThat(second.getInstructions()).containsExactly("Educational payout", "Ref TPL-1");
    }

    @Test
    void newRequestGetsFreshIdentityAndStatus() {
        TransferTemplate copy = original.copy();
        assertThat(copy).isNotSameAs(original);
        assertThat(copy.getId()).isNull();
        assertThat(copy.getSourceTemplateId()).isEqualTo(10L);

        TransferRequest request = copy.withReceiver(2L).toTransferRequest(Instant.now());
        assertThat(request.getId()).isNull();
        assertThat(request.getStatus()).isEqualTo(TransferStatus.DRAFT);
        assertThat(request.getTemplateId()).isEqualTo(10L);
        assertThat(request.getAssetCode()).isEqualTo("USD");
        assertThat(request.getFromAccountId()).isEqualTo(3L);
    }

    @Test
    void storedOriginalIsReadOnly() {
        assertThatThrownBy(() -> original.withReceiver(2L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> original.addInstruction("x")).isInstanceOf(IllegalStateException.class);
        assertThat(original.getToAccountId()).isNull();
    }

    @Test
    void receiverIsRequired() {
        assertThatThrownBy(() -> original.copy().toTransferRequest(Instant.now()))
                .isInstanceOf(IllegalStateException.class);
    }
}
