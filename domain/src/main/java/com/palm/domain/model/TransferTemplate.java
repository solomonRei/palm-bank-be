package com.palm.domain.model;

import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * PATTERN: Prototype (creational).
 * <p>
 * Prepared template of a transfer (sender, asset, quantity, instructions). The operator copies it
 * with {@link #copy()}, changes the receiver on the copy and turns the copy into a new
 * {@link TransferRequest}. The copy has no id, and its mutable instruction list is a new list,
 * so neither the original template nor previously created requests are affected.
 * The stored original is read-only: the {@code with*}/{@code add*} modifiers work on copies only.
 */
@Getter
public class TransferTemplate implements Prototype<TransferTemplate> {

    private final Long id;
    private final String name;
    private final Long fromAccountId;
    private Long toAccountId;
    private final String assetCode;
    private BigDecimal quantity;
    private final List<String> instructions;
    /** Template this object was copied from (null for an original). */
    private final Long sourceTemplateId;

    public TransferTemplate(Long id, String name, Long fromAccountId, Long toAccountId, String assetCode,
                            BigDecimal quantity, List<String> instructions) {
        this(id, name, fromAccountId, toAccountId, assetCode, quantity, instructions, null);
    }

    private TransferTemplate(Long id, String name, Long fromAccountId, Long toAccountId, String assetCode,
                             BigDecimal quantity, List<String> instructions, Long sourceTemplateId) {
        this.id = id;
        this.name = name;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.assetCode = assetCode;
        this.quantity = quantity;
        this.instructions = new ArrayList<>(instructions == null ? List.of() : instructions);
        this.sourceTemplateId = sourceTemplateId;
    }

    /** Deep copy: new identity (id = null) and an independent instruction list. */
    @Override
    public TransferTemplate copy() {
        Long source = id != null ? id : sourceTemplateId;
        return new TransferTemplate(null, name, fromAccountId, toAccountId, assetCode, quantity,
                new ArrayList<>(instructions), source);
    }

    public TransferTemplate withReceiver(Long receiverAccountId) {
        requireCopy();
        this.toAccountId = receiverAccountId;
        return this;
    }

    public TransferTemplate withQuantity(BigDecimal newQuantity) {
        requireCopy();
        this.quantity = newQuantity;
        return this;
    }

    public TransferTemplate addInstruction(String instruction) {
        requireCopy();
        this.instructions.add(instruction);
        return this;
    }

    /** Protects the stored original: only a clone (id == null) may be changed. */
    private void requireCopy() {
        if (id != null) {
            throw new IllegalStateException("Template " + id + " is a stored original; call copy() first");
        }
    }

    /** Creates a brand-new DRAFT request from this (copied) template. */
    public TransferRequest toTransferRequest(Instant now) {
        if (toAccountId == null) {
            throw new IllegalStateException("Receiver account must be set on the template copy");
        }
        return TransferRequest.draft(fromAccountId, toAccountId, assetCode, quantity, now).toBuilder()
                .templateId(sourceTemplateId != null ? sourceTemplateId : id)
                .instructions(new ArrayList<>(instructions))
                .build();
    }

    public List<String> getInstructions() {
        return List.copyOf(instructions);
    }
}
