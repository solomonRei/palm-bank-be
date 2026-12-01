package com.palm.eligibility.service;

import com.palm.messaging.trace.TraceContext;
import com.palm.eligibility.persistence.DocumentOverrideRepository;
import com.palm.eligibility.persistence.DocumentOverrideEntity;
import com.palm.common.exceptions.ErrorCode;
import com.palm.common.exceptions.TransferException;
import com.palm.domain.ach.AchRequest;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventPublisher;
import com.palm.domain.event.TransferEventType;
import com.palm.domain.model.AssetType;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.order.OrderStatus;
import com.palm.domain.order.OrderType;
import com.palm.domain.port.AssetCatalog;
import com.palm.eligibility.client.IamClient;
import com.palm.eligibility.client.RemoteServiceException;
import com.palm.eligibility.client.dto.IamDtos.BankRelationship;
import com.palm.eligibility.client.dto.IamDtos.User;
import com.palm.eligibility.persistence.OrderEntity;
import com.palm.eligibility.persistence.OrderLegEntity;
import com.palm.eligibility.persistence.OrderLegRepository;
import com.palm.eligibility.persistence.OrderRepository;
import com.palm.eligibility.service.EligibilityEvaluator.Evaluation;
import com.palm.eligibility.web.dto.Dtos.CreateAchTransferRequest;
import com.palm.eligibility.web.dto.Dtos.CreateTransferRequest;
import com.palm.eligibility.web.dto.Dtos.LegRequest;
import com.palm.eligibility.web.dto.Dtos.OrderView;
import com.palm.eligibility.web.dto.Dtos.SubmitResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * PATTERN: Facade (structural) - one entry point for the API over the rule chains, the remote
 * services, the order book and the outbox.
 * <p>
 * Order lifecycle here: DRAFT -> (check) ELIGIBLE/INELIGIBLE -> (approve) -> (submit) QUEUED.
 * From QUEUED on the order belongs to EsPortfolio; {@code TransactionStatusListener} moves it on.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    public static final String APPROVER_ROLE = Actors.HO;
    public static final String SOURCE_API = "API";

    private final OrderRepository repository;
    private final OrderMapper mapper;
    private final OrderViews views;
    private final OrderEvents orderEvents;
    private final EligibilityEvaluator journalEvaluator;
    private final AchEvaluator achEvaluator;
    private final AssetCatalog assets;
    private final TransferEventPublisher observers;
    private final IamClient iam;
    private final Actors actors;
    private final DocumentGate documentGate;
    private final DocumentOverrideRepository overrides;
    private final OrderLegRepository legRepository;
    private final Clock clock;

    public static String orderRef(Long id) {
        return "ORD-" + id;
    }

    /** Ledger reference of a transaction: the order reference when the order has one, ORD-{id}-{n} otherwise. */
    public static String legRef(String orderRef, int legNo, int legCount) {
        return legCount == 1 ? orderRef : orderRef + "-" + legNo;
    }

    // ---------------------------------------------------------------- create

    /**
     * A journal of one asset, or of several ({@code legs}): one order whose transactions - one per asset -
     * are checked one by one and settled together.
     */
    @Transactional
    public OrderView createJournal(CreateTransferRequest req) {
        List<Line> lines = lines(req);
        Actors.Actor actor = actors.resolve(req.createdBy());
        actors.requireAccess(actor, req.fromAccountId());
        OrderType header = lines.stream().anyMatch(l -> l.type() == OrderType.JOURNAL_SECURITIES)
                ? OrderType.JOURNAL_SECURITIES : OrderType.JOURNAL_CASH;
        OrderEntity e = draft(header, actor);
        e.setFromAccountId(req.fromAccountId());
        e.setToAccountId(req.toAccountId());
        e.setAssetCode(lines.get(0).assetCode());
        e.setQuantity(lines.get(0).quantity());
        List<OrderLegEntity> legs = lines.stream()
                .map(l -> new OrderLegEntity(null, 0, null, l.type(), l.assetCode(), l.quantity())).toList();
        String what = lines.size() == 1 ? describe(e)
                : "journal of " + lines.size() + " transactions ("
                + String.join(", ", lines.stream().map(l -> l.quantity().stripTrailingZeros().toPlainString() + " "
                + l.assetCode()).toList()) + ") from " + e.getFromAccountId() + " to " + e.getToAccountId();
        return created(e, legs, "Created DRAFT " + what);
    }

    /** One requested transaction, normalised. */
    record Line(String assetCode, BigDecimal quantity, OrderType type) {
    }

    private List<Line> lines(CreateTransferRequest req) {
        List<LegRequest> requested = req.lines();
        if (requested.isEmpty()) {
            throw new ServiceException(400, "ASSET_REQUIRED", "Give assetCode and quantity, or at least one leg");
        }
        List<Line> lines = requested.stream().map(l -> {
            String code = l.assetCode().trim().toUpperCase();
            AssetType type = assets.findByCode(code).map(a -> a.getType()).orElse(AssetType.SECURITY);
            return new Line(code, l.quantity(), OrderType.journalOf(type));
        }).toList();
        if (lines.stream().map(Line::assetCode).distinct().count() != lines.size()) {
            throw new ServiceException(400, "DUPLICATE_LEG_ASSET", "Each asset may appear in one transaction only");
        }
        return lines;
    }

    @Transactional
    public OrderView createAch(CreateAchTransferRequest req) {
        OrderType type = OrderType.achOf(req.direction());
        Actors.Actor actor = actors.resolve(req.createdBy());
        actors.requireAccess(actor, req.accountId());
        OrderEntity e = draft(type, actor);
        if (type == OrderType.ACH_DEPOSIT) {
            e.setToAccountId(req.accountId());
        } else {
            e.setFromAccountId(req.accountId());
        }
        e.setAssetCode(AchRequest.USD);
        e.setQuantity(req.amount());
        e.setBankRelationshipId(req.bankRelationshipId());
        e.setBankLast4(iam.findBankRelationship(req.bankRelationshipId()).map(BankRelationship::accountNumberLast4)
                .orElse(null));
        e.setIraTaxYear(req.iraTaxYear());
        return created(e, List.of(new OrderLegEntity(null, 0, null, type, e.getAssetCode(), e.getQuantity())),
                "Created DRAFT " + describe(e));
    }

    private OrderEntity draft(OrderType type, Actors.Actor actor) {
        Instant now = clock.instant();
        OrderEntity e = new OrderEntity();
        e.setOrderType(type);
        e.setStatus(OrderStatus.DRAFT);
        e.setCreatedBy(actor.username());
        e.setImpersonatedBy(actor.impersonatedBy());
        e.setCreatedAt(now);
        e.setUpdatedAt(now);
        return e;
    }

    private OrderView created(OrderEntity e, List<OrderLegEntity> legs, String description) {
        repository.save(e);
        e.setOrderRef(orderRef(e.getId()));
        for (int i = 0; i < legs.size(); i++) {
            OrderLegEntity leg = legs.get(i);
            leg.setOrderId(e.getId());
            leg.setLegNo(i + 1);
            leg.setLegRef(legRef(e.getOrderRef(), i + 1, legs.size()));
            legRepository.save(leg);
        }
        orderEvents.created(e);
        observers.publish(new TransferEvent(TransferEventType.TRANSFER_CREATED, e.getId(), null, null,
                description + " by " + by(e.getCreatedBy(), e.getImpersonatedBy()), e.getCreatedAt()));
        return views.view(e, false);
    }

    // ---------------------------------------------------------------- read

    @Transactional(readOnly = true)
    public List<OrderView> list(Long accountId, OrderStatus status, OrderType type) {
        java.util.Set<Long> visible = TraceContext.user() == null ? null : actors.visibleAccounts(actors.resolve(null));
        return repository.search(accountId, status, type).stream()
                .filter(e -> visible == null || visible.contains(e.getFromAccountId()) || visible.contains(e.getToAccountId()))
                .map(e -> views.view(e, false)).toList();
    }

    @Transactional(readOnly = true)
    public OrderView get(Long id) {
        return views.view(load(id), true);
    }

    // ---------------------------------------------------------------- eligibility

    /** Runs the chain that fits the order type and stores the decision (DRAFT/ELIGIBLE/INELIGIBLE only). */
    @Transactional
    public EligibilityView check(Long id) {
        OrderEntity e = repository.findForUpdate(id).orElseThrow(() -> notFound(id));
        if (!e.getStatus().isCheckable()) {
            throw new ServiceException(409, "ORDER_NOT_CHECKABLE", "Order " + id + " is " + e.getStatus()
                    + "; eligibility can only be checked before submission");
        }
        return apply(e, evaluate(e), SOURCE_API);
    }

    /** Dry run of a journal (one asset or several legs) that is not stored. */
    public EligibilityView dryRun(CreateTransferRequest req) {
        List<Line> lines = lines(req);
        List<DocumentGate.Gated> each = lines.stream().map(l -> documentGate.apply(journalEvaluator.evaluate(
                TransferRequest.draft(req.fromAccountId(), req.toAccountId(), l.assetCode(), l.quantity(),
                        clock.instant())), req.fromAccountId(), List.of())).toList();
        return EligibilityView.of(each.size() == 1 ? each.get(0)
                : combine(null, lines.stream().map(Line::assetCode).toList(), each));
    }

    /** Dry run of an ACH transfer that is not stored. */
    public EligibilityView dryRunAch(CreateAchTransferRequest req) {
        return EligibilityView.of(documentGate.apply(achEvaluator.evaluate(new AchRequest(null, req.accountId(),
                req.bankRelationshipId(), req.direction(), req.amount(), AchRequest.USD, req.iraTaxYear())),
                req.accountId(), List.of()));
    }

    /** Rule chain for the order type, then the document gate with this order's Home Office overrides. */
    DocumentGate.Gated evaluate(OrderEntity e) {
        Long documentAccount = e.getFromAccountId() != null ? e.getFromAccountId() : e.getToAccountId();
        List<DocumentOverrideEntity> active = overrides.findByOrderIdAndRevokedAtIsNullOrderByIdAsc(e.getId());
        List<OrderLegEntity> legs = legRepository.findByOrderIdOrderByLegNoAsc(e.getId());
        if (legs.size() <= 1) {
            Evaluation raw = e.getOrderType().isAch() ? achEvaluator.evaluate(mapper.toAchRequest(e))
                    : journalEvaluator.evaluate(mapper.toTransferRequest(e));
            DocumentGate.Gated gated = documentGate.apply(raw, documentAccount, active);
            legs.forEach(l -> record(e, l, gated));
            return gated;
        }
        // several transactions: each one goes through the chain on its own, the order needs all of them
        List<DocumentGate.Gated> each = legs.stream().map(l -> documentGate.apply(
                journalEvaluator.evaluate(mapper.toTransferRequest(e, l)), documentAccount, active)).toList();
        for (int i = 0; i < legs.size(); i++) {
            record(e, legs.get(i), each.get(i));
        }
        return combine(e.getId(), legs.stream().map(OrderLegEntity::getAssetCode).toList(), each);
    }

    private void record(OrderEntity e, OrderLegEntity leg, DocumentGate.Gated gated) {
        leg.setLastDecision(gated.result().getDecision().name());
        leg.setLastResult(mapper.toJson(EligibilityView.of(gated)));
        if (!e.getOrderType().isAch()) {
            gated.result().getAssetType().ifPresent(t -> leg.setOrderType(OrderType.journalOf(t)));
        }
    }

    /**
     * One decision for an order of several transactions: ELIGIBLE only if every transaction is. Reasons,
     * conditions and warnings are prefixed with the asset they belong to; a condition (e.g. approval) or a
     * required document raised by any transaction applies to the whole order.
     */
    static DocumentGate.Gated combine(Long orderId, List<String> assetCodes, List<DocumentGate.Gated> each) {
        EligibilityResult first = each.get(0).result();
        EligibilityResult.Builder b = EligibilityResult.builder()
                .transferId(orderId == null ? first.getTransferId() : orderId)
                .rulesVersion(first.getRulesVersion())
                .checkedAt(first.getCheckedAt());
        java.util.Set<String> rules = new java.util.LinkedHashSet<>();
        java.util.Set<com.palm.domain.eligibility.ConditionCode> conditions = new java.util.HashSet<>();
        java.util.Set<AssetType> types = new java.util.HashSet<>();
        java.util.Map<String, DocumentGate.Requirement> documents = new java.util.LinkedHashMap<>();
        boolean categorySet = false;
        boolean authorizationSet = false;
        Long receiverOwner = null;
        for (int i = 0; i < each.size(); i++) {
            String p = "[" + assetCodes.get(i) + "] ";
            DocumentGate.Gated g = each.get(i);
            EligibilityResult r = g.result();
            rules.addAll(r.getCheckedRules());
            r.getReasons().forEach(x -> b.addReason(x.code(), p + x.message(), x.rule()));
            r.getConditions().stream().filter(c -> conditions.add(c.code()))
                    .forEach(c -> b.addCondition(c.code(), p + c.message(), c.rule()));
            r.getWarnings().forEach(w -> b.addWarning(w.code(), p + w.message(), w.rule()));
            if (!categorySet && r.getCategory().isPresent()) {
                b.category(r.getCategory().get());
                categorySet = true;
            }
            if (!authorizationSet && r.getAuthorization().isPresent()) {
                b.authorization(r.getAuthorization().get());
                authorizationSet = true;
            }
            r.getAssetType().ifPresent(types::add);
            g.documents().forEach(d -> documents.putIfAbsent(d.code(), d));
            if (receiverOwner == null) {
                receiverOwner = g.evaluation().receiverOwnerPartyId();
            }
        }
        rules.forEach(b::addCheckedRule);
        if (types.size() == 1) {
            b.assetType(types.iterator().next());
        }
        b.strategy("MULTI_ASSET (" + each.size() + " transactions)");
        return new DocumentGate.Gated(new Evaluation(b.build(), receiverOwner), List.copyOf(documents.values()));
    }

    /** Stores an evaluation and moves the order to ELIGIBLE / INELIGIBLE. */
    EligibilityView apply(OrderEntity e, DocumentGate.Gated gated, String source) {
        Evaluation evaluation = gated.evaluation();
        EligibilityResult r = evaluation.result();
        EligibilityView view = EligibilityView.of(gated);
        OrderStatus previous = e.moveTo(r.isEligible() ? OrderStatus.ELIGIBLE : OrderStatus.INELIGIBLE, r.getCheckedAt());
        e.setLastDecision(r.getDecision().name());
        e.setLastCheckedAt(r.getCheckedAt());
        e.setRulesVersion(r.getRulesVersion());
        e.setLastResult(mapper.toJson(view));
        e.setCategory(view.category());
        e.setBeneficiaryPartyId(evaluation.receiverOwnerPartyId());
        e.setAuthorizationId(view.authorization() == null ? null : view.authorization().id());
        e.setAuthorizationType(view.authorization() == null ? null : view.authorization().type());
        e.setApprovalRequired(r.isEligible() && r.isApprovalRequired());
        r.getAssetType().filter(t -> !e.getOrderType().isAch()).ifPresent(t -> e.setOrderType(OrderType.journalOf(t)));
        observers.publish(new TransferEvent(TransferEventType.ELIGIBILITY_CHECKED, e.getId(),
                r.getAssetType().orElse(null), r.getDecision(), summary(view), r.getCheckedAt()));
        orderEvents.statusChanged(e, previous, source, summary(view));
        return view;
    }

    // ---------------------------------------------------------------- approval and cancel

    /**
     * Four-eyes approval by Home Office. The approver may be neither the creator nor the user who created the
     * order on the creator's behalf (impersonation), and may not approve while impersonating the creator.
     */
    @Transactional
    public OrderView approve(Long id, String approver) {
        Actors.Actor actor = actors.resolve(approver);
        if (!actor.has(APPROVER_ROLE)) {
            throw ServiceException.approverNotAuthorized("User '" + actor.username()
                    + "' is not an active Home Office (" + APPROVER_ROLE + ") user");
        }
        User user = actor.user();
        OrderEntity e = repository.findForUpdate(id).orElseThrow(() -> notFound(id));
        if (e.getStatus() != OrderStatus.ELIGIBLE || !e.isApprovalRequired()) {
            throw new TransferException(ErrorCode.APPROVAL_NOT_APPLICABLE, "Order " + id + " is " + e.getStatus()
                    + (e.isApprovalRequired() ? "" : " and does not require approval"));
        }
        if (e.isApproved()) {
            throw new TransferException(ErrorCode.APPROVAL_NOT_APPLICABLE, "Order " + id + " was already approved by "
                    + e.getApprovedBy());
        }
        if (actor.involves(e.getCreatedBy()) || actor.involves(e.getImpersonatedBy())) {
            throw new TransferException(ErrorCode.FOUR_EYES_VIOLATION, "User '" + actor.describe()
                    + "' took part in creating order " + id + " (" + by(e.getCreatedBy(), e.getImpersonatedBy())
                    + ") and cannot approve it");
        }
        Instant now = clock.instant();
        e.setApprovedBy(user.username());
        e.setApprovedByImpersonator(actor.impersonatedBy());
        e.setApprovedAt(now);
        e.setUpdatedAt(now);
        observers.publish(new TransferEvent(TransferEventType.TRANSFER_APPROVED, id, null, null,
                "Approved by " + actor.describe() + " (created by " + by(e.getCreatedBy(), e.getImpersonatedBy()) + ")",
                now));
        return views.view(e, true);
    }

    @Transactional
    public OrderView cancel(Long id, String canceledByBody) {
        Actors.Actor actor = actors.resolve(canceledByBody);
        String canceledBy = actor.describe();
        OrderEntity e = repository.findForUpdate(id).orElseThrow(() -> notFound(id));
        actors.requireAccess(actor, e.getFromAccountId() != null ? e.getFromAccountId() : e.getToAccountId());
        if (!e.getStatus().isCancelable()) {
            throw new ServiceException(409, "ORDER_NOT_CANCELABLE", "Order " + id + " is " + e.getStatus()
                    + "; only orders that were not submitted can be canceled");
        }
        OrderStatus previous = e.moveTo(OrderStatus.CANCELED, clock.instant());
        e.setReason("Canceled by " + canceledBy);
        orderEvents.statusChanged(e, previous, SOURCE_API, "canceled by " + canceledBy);
        observers.publish(new TransferEvent(TransferEventType.ORDER_CANCELED, id, null, null,
                "Canceled by " + canceledBy, clock.instant()));
        return views.view(e, true);
    }

    // ---------------------------------------------------------------- submit (queue)

    /**
     * Sends an ELIGIBLE order to the execution queue:
     * <ol>
     *   <li>lock the row; a repeat with the same Idempotency-Key returns the stored state;</li>
     *   <li>re-check against fresh IAM/EsPortfolio data (balances, holds, documents change);</li>
     *   <li>documents and four-eyes approval must be complete;</li>
     *   <li>reserve a one-time LOA in IAM (released again if execution fails);</li>
     *   <li>QUEUED + {@code OrderSubmitted} command in the outbox - one local transaction.</li>
     * </ol>
     */
    @Transactional
    public SubmitResponse submit(Long id, String idempotencyKey) {
        OrderEntity e = repository.findForUpdate(id).orElseThrow(() -> notFound(id));
        if (e.getSubmittedAt() != null) {
            if (idempotencyKey.equals(e.getExecutionKey())) {
                return new SubmitResponse(true, true, "Already submitted with this Idempotency-Key; order is "
                        + e.getStatus(), views.view(e, true), mapper.fromJson(e.getLastResult()));
            }
            throw new TransferException(ErrorCode.TRANSFER_ALREADY_EXECUTED,
                    "Order " + id + " was already submitted with another Idempotency-Key");
        }
        if (e.getStatus() != OrderStatus.ELIGIBLE) {
            throw new TransferException(ErrorCode.TRANSFER_NOT_ELIGIBLE, "Order " + id + " is " + e.getStatus());
        }
        boolean wasApproved = e.isApproved();
        DocumentGate.Gated evaluation = evaluate(e);
        EligibilityResult result = evaluation.result();
        EligibilityView view = apply(e, evaluation, "SUBMIT_RECHECK");
        if (!result.isEligible()) {
            return new SubmitResponse(false, false, "Order is no longer eligible", views.view(e, true), view);
        }
        if (!result.getMissingDocuments().isEmpty()) {
            throw ServiceException.documentRequired("Documents missing in IAM: " + String.join(", ",
                    result.getMissingDocuments().stream().map(c -> c.code().name()).toList()));
        }
        if (e.isApprovalRequired() && !wasApproved) {
            throw new TransferException(ErrorCode.APPROVAL_REQUIRED,
                    "Order " + id + " requires approval by a second operator before submission");
        }

        Long loaId = "LOA".equals(e.getAuthorizationType()) ? e.getAuthorizationId() : null;
        if (loaId != null) {
            try {
                iam.consume(loaId, e.getOrderRef());
                e.setLoaConsumed(true);
            } catch (RemoteServiceException ex) {
                throw new ServiceException(409, ex.getCode(), "LOA " + loaId + " cannot be used: " + ex.getMessage());
            }
        }
        try {
            Instant now = clock.instant();
            e.setSubmittedAt(now);
            e.setExecutionKey(idempotencyKey);
            OrderStatus previous = e.moveTo(OrderStatus.QUEUED, now);
            orderEvents.submitted(e, legRepository.findByOrderIdOrderByLegNoAsc(e.getId()));
            orderEvents.statusChanged(e, previous, SOURCE_API, "submitted, Idempotency-Key " + idempotencyKey);
            repository.flush();
        } catch (RuntimeException ex) {
            releaseLoa(e, "submission failed: " + ex.getMessage());
            throw ex;
        }
        return new SubmitResponse(true, false, "Queued for execution as " + e.getOrderRef(), views.view(e, true), view);
    }

    /** Compensation: return a one-time LOA so it can be used again. Best effort - logged on failure. */
    public void releaseLoa(OrderEntity e, String why) {
        if (!e.isLoaConsumed() || e.getAuthorizationId() == null) {
            return;
        }
        try {
            iam.release(e.getAuthorizationId(), e.getOrderRef());
            e.setLoaConsumed(false);
            log.info("LOA {} released for {}: {}", e.getAuthorizationId(), e.getOrderRef(), why);
        } catch (RuntimeException ex) {
            log.error("Compensation failed: LOA {} stays consumed by {}: {}", e.getAuthorizationId(), e.getOrderRef(),
                    ex.getMessage());
        }
    }

    // ---------------------------------------------------------------- document overrides (Home Office)

    /** HO waives one DOCUMENT condition for this order; the order is re-checked right away. */
    @Transactional
    public OrderView overrideDocument(Long id, String conditionCode, String reason, String grantedByBody) {
        Actors.Actor actor = actors.requireHo(grantedByBody, "HO_REQUIRED");
        com.palm.domain.eligibility.ConditionCode code;
        try {
            code = com.palm.domain.eligibility.ConditionCode.valueOf(conditionCode.trim());
        } catch (IllegalArgumentException ex) {
            code = null;
        }
        if (code == null || code.kind() != com.palm.domain.eligibility.ConditionCode.Kind.DOCUMENT) {
            throw new ServiceException(400, "NOT_A_DOCUMENT_CONDITION", "'" + conditionCode
                    + "' is not a document requirement; only DOCUMENT conditions can be overridden");
        }
        OrderEntity e = repository.findForUpdate(id).orElseThrow(() -> notFound(id));
        if (!e.getStatus().isCheckable()) {
            throw new ServiceException(409, "ORDER_NOT_CHECKABLE", "Order " + id + " is " + e.getStatus()
                    + "; documents can only be overridden before submission");
        }
        String codeName = code.name();
        if (overrides.findByOrderIdAndRevokedAtIsNullOrderByIdAsc(id).stream()
                .noneMatch(o -> o.getConditionCode().equals(codeName))) {
            DocumentOverrideEntity o = new DocumentOverrideEntity();
            o.setOrderId(id);
            o.setConditionCode(codeName);
            o.setReason(reason.trim());
            o.setGrantedBy(actor.username());
            o.setImpersonatedBy(actor.impersonatedBy());
            o.setGrantedAt(clock.instant());
            overrides.saveAndFlush(o);
            observers.publish(new TransferEvent(TransferEventType.DOCUMENT_OVERRIDDEN, id, null, null,
                    codeName + " overridden by " + actor.describe() + ": " + o.getReason(), o.getGrantedAt()));
        }
        apply(e, evaluate(e), "DOCUMENT_OVERRIDE");
        return views.view(e, true);
    }

    @Transactional
    public OrderView revokeDocumentOverride(Long id, Long overrideId, String revokedByBody) {
        Actors.Actor actor = actors.requireHo(revokedByBody, "HO_REQUIRED");
        OrderEntity e = repository.findForUpdate(id).orElseThrow(() -> notFound(id));
        DocumentOverrideEntity o = overrides.findById(overrideId).filter(x -> x.getOrderId().equals(id))
                .orElseThrow(() -> new ServiceException(404, "OVERRIDE_NOT_FOUND",
                        "Override " + overrideId + " of order " + id + " not found"));
        if (o.isActive()) {
            o.setRevokedBy(actor.username());
            o.setRevokedAt(clock.instant());
            observers.publish(new TransferEvent(TransferEventType.DOCUMENT_OVERRIDE_REVOKED, id, null, null,
                    o.getConditionCode() + " override removed by " + actor.describe(), o.getRevokedAt()));
        }
        if (e.getStatus().isCheckable()) {
            apply(e, evaluate(e), "DOCUMENT_OVERRIDE");
        }
        return views.view(e, true);
    }

    // ---------------------------------------------------------------- helpers

    public static String by(String user, String impersonatedBy) {
        return impersonatedBy == null ? user : user + " (impersonated by " + impersonatedBy + ")";
    }

    OrderEntity load(Long id) {
        return repository.findById(id).orElseThrow(() -> notFound(id));
    }

    static TransferException notFound(Long id) {
        return new TransferException(ErrorCode.TRANSFER_NOT_FOUND, "Order " + id + " not found");
    }

    static String describe(OrderEntity e) {
        String amount = e.getQuantity().stripTrailingZeros().toPlainString() + " " + e.getAssetCode();
        return switch (e.getOrderType()) {
            case ACH_DEPOSIT -> "ACH deposit of " + amount + " from bank link " + e.getBankRelationshipId()
                    + " to account " + e.getToAccountId();
            case ACH_WITHDRAWAL -> "ACH withdrawal of " + amount + " from account " + e.getFromAccountId()
                    + " to bank link " + e.getBankRelationshipId();
            default -> e.getOrderType() + " " + amount + " from " + e.getFromAccountId() + " to " + e.getToAccountId();
        };
    }

    static String summary(EligibilityView v) {
        StringBuilder sb = new StringBuilder(v.decision());
        if (v.category() != null) sb.append(" [").append(v.category()).append(']');
        v.reasons().forEach(r -> sb.append("; ").append(r.code()));
        v.conditions().forEach(c -> sb.append("; condition ").append(c.code()));
        v.warnings().forEach(w -> sb.append("; warning ").append(w.code()));
        return sb.toString();
    }
}
