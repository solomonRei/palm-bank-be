package com.palm.portfolio.rebalance;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.messaging.Topology;
import com.palm.messaging.contract.Contracts.RebalanceEvaluated;
import com.palm.messaging.outbox.OutboxWriter;
import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.AssetType;
import com.palm.portfolio.entity.PositionEntity;
import com.palm.portfolio.rebalance.RebalanceDtos.AccountModelResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.Allocation;
import com.palm.portfolio.rebalance.RebalanceDtos.DriftResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.EvaluationResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.ExecutionResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.ModelRequest;
import com.palm.portfolio.rebalance.RebalanceDtos.ModelResponse;
import com.palm.portfolio.rebalance.RebalanceDtos.ProposalResponse;
import com.palm.portfolio.repository.AssetRepository;
import com.palm.portfolio.repository.PositionRepository;
import com.palm.portfolio.service.PortfolioException;
import com.palm.portfolio.service.PositionCreator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Model portfolios, drift against the model and rebalancing. Values use the last price; the model's
 * base currency is USD (positions in other currencies are not part of the model).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RebalanceService {

    static final String BASE_CURRENCY = "USD";
    private static final BigDecimal DEFAULT_ABSOLUTE_BAND = BigDecimal.valueOf(5);
    private static final BigDecimal DEFAULT_RELATIVE_BAND = BigDecimal.valueOf(25);

    private final ModelPortfolioRepository models;
    private final AccountModelRepository accountModels;
    private final RebalanceEvaluationRepository evaluations;
    private final RebalanceTradeRepository trades;
    private final AssetRepository assets;
    private final PositionRepository positions;
    private final PositionCreator positionCreator;
    private final OutboxWriter outbox;
    private final ObjectMapper mapper;
    private final Clock clock;

    // ------------------------------------------------------------------ models

    @Transactional(readOnly = true)
    public List<ModelResponse> listModels() {
        return models.findAll().stream().sorted((a, b) -> a.getId().compareTo(b.getId())).map(RebalanceService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ModelResponse getModel(Long id) {
        return toResponse(model(id));
    }

    @Transactional
    public ModelResponse createModel(ModelRequest request) {
        models.findByNameIgnoreCase(request.name().trim()).ifPresent(m -> {
            throw new PortfolioException(HttpStatus.CONFLICT, "MODEL_NAME_TAKEN", "Model '" + m.getName() + "' exists");
        });
        ModelPortfolioEntity model = new ModelPortfolioEntity();
        apply(model, request);
        return toResponse(models.saveAndFlush(model));
    }

    @Transactional
    public ModelResponse updateModel(Long id, ModelRequest request) {
        ModelPortfolioEntity model = model(id);
        models.findByNameIgnoreCase(request.name().trim()).filter(m -> !m.getId().equals(id)).ifPresent(m -> {
            throw new PortfolioException(HttpStatus.CONFLICT, "MODEL_NAME_TAKEN", "Model '" + m.getName() + "' exists");
        });
        model.getAllocations().clear();
        models.flush(); // orphan removal first, so the unique (model, asset) constraint sees no duplicates
        apply(model, request);
        return toResponse(models.saveAndFlush(model));
    }

    @Transactional
    public AccountModelResponse assign(Long accountId, Long modelId) {
        ModelPortfolioEntity model = model(modelId);
        AccountModelEntity link = accountModels.findById(accountId).orElseGet(AccountModelEntity::new);
        link.setAccountId(accountId);
        link.setModelId(model.getId());
        link.setAssignedAt(clock.instant());
        accountModels.save(link);
        return new AccountModelResponse(accountId, model.getId(), model.getName(), link.getAssignedAt());
    }

    // ------------------------------------------------------------------ drift and proposal

    @Transactional(readOnly = true)
    public DriftResponse drift(Long accountId) {
        Context ctx = context(accountId);
        return toDrift(accountId, ctx.model(), DriftCalculator.analyze(ctx.spec(), ctx.cash(), ctx.holdings()));
    }

    @Transactional(readOnly = true)
    public ProposalResponse proposal(Long accountId) {
        Context ctx = context(accountId);
        DriftCalculator.Proposal p = DriftCalculator.propose(ctx.spec(), ctx.cash(), ctx.holdings());
        return new ProposalResponse(accountId, ctx.model().getId(), ctx.model().getName(),
                p.analysis().rebalanceRequired(), p.analysis().totalValue(), p.analysis().cash(), p.cashBuffer(),
                p.cashAfter(), p.trades(), p.skipped());
    }

    /** Simulated execution at the last price: positions and cash change, every fill is recorded. */
    @Transactional
    public ExecutionResponse execute(Long accountId) {
        Context ctx = context(accountId);
        DriftCalculator.Proposal p = DriftCalculator.propose(ctx.spec(), ctx.cash(), ctx.holdings());
        Instant now = clock.instant();
        String batchRef = "RB-" + accountId + "-" + now.toEpochMilli();

        Set<String> codes = new TreeSet<>();
        codes.add(BASE_CURRENCY);
        p.trades().forEach(t -> codes.add(t.assetCode()));
        for (String code : codes) {
            try {
                positionCreator.ensureExists(accountId, code);
            } catch (DataIntegrityViolationException createdConcurrently) {
                // exists now
            }
        }
        Map<String, PositionEntity> locked = new HashMap<>();
        for (String code : codes) { // fixed (alphabetical) lock order
            locked.put(code, positions.findForUpdate(accountId, code).orElseThrow());
        }
        PositionEntity cash = locked.get(BASE_CURRENCY);
        for (DriftCalculator.Trade t : p.trades()) {
            PositionEntity position = locked.get(t.assetCode());
            if ("SELL".equals(t.side())) {
                position.debit(t.quantity());
                cash.credit(t.notional());
            } else {
                cash.debit(t.notional());
                position.credit(t.quantity());
            }
            RebalanceTradeEntity fill = new RebalanceTradeEntity();
            fill.setBatchRef(batchRef);
            fill.setAccountId(accountId);
            fill.setModelId(ctx.model().getId());
            fill.setSide(t.side());
            fill.setAssetCode(t.assetCode());
            fill.setQuantity(t.quantity());
            fill.setPrice(t.price());
            fill.setNotional(t.notional());
            fill.setExecutedAt(now);
            trades.save(fill);
        }
        positions.flush();
        log.info("Rebalance {} executed for account {}: {} trades", batchRef, accountId, p.trades().size());
        evaluate(accountId, batchRef);
        return new ExecutionResponse(batchRef, accountId, ctx.model().getId(), p.trades(), p.skipped(),
                drift(accountId), now);
    }

    // ------------------------------------------------------------------ evaluation (listener + history)

    /**
     * Stores the drift check and publishes {@code RebalanceEvaluated} ({@code portfolio.rebalance.required}
     * or {@code .evaluated}). Accounts without a model are not evaluated.
     */
    @Transactional
    public Optional<EvaluationResponse> evaluate(Long accountId, String trigger) {
        Optional<AccountModelEntity> link = accountModels.findById(accountId);
        if (link.isEmpty()) {
            return Optional.empty();
        }
        Context ctx = context(accountId);
        DriftCalculator.Proposal p = DriftCalculator.propose(ctx.spec(), ctx.cash(), ctx.holdings());
        DriftCalculator.Analysis a = p.analysis();
        List<RebalanceEvaluated.Drift> drifts = a.rows().stream()
                .map(r -> new RebalanceEvaluated.Drift(r.assetCode(), r.targetPct(), r.actualPct(), r.driftPp(),
                        r.outsideBand()))
                .toList();
        List<RebalanceEvaluated.ProposedTrade> proposal = a.rebalanceRequired()
                ? p.trades().stream().map(t -> new RebalanceEvaluated.ProposedTrade(t.side(), t.assetCode(),
                t.quantity(), t.notional())).toList()
                : List.of();
        Instant now = clock.instant();
        RebalanceEvaluationEntity e = new RebalanceEvaluationEntity();
        e.setAccountId(accountId);
        e.setModelId(ctx.model().getId());
        e.setModelName(ctx.model().getName());
        e.setTrigger(trigger == null ? "MANUAL" : trigger);
        e.setRebalanceRequired(a.rebalanceRequired());
        e.setMaxAbsoluteDriftPp(a.maxAbsoluteDriftPp());
        e.setTotalValue(a.totalValue());
        e.setDriftsJson(json(drifts));
        e.setProposalJson(json(proposal));
        e.setEvaluatedAt(now);
        evaluations.saveAndFlush(e);

        RebalanceEvaluated event = new RebalanceEvaluated(accountId, ctx.model().getId(), ctx.model().getName(),
                a.rebalanceRequired(), a.maxAbsoluteDriftPp(), drifts, proposal, e.getTrigger(), now);
        outbox.enqueue(Topology.EVENTS, Topology.RK_REBALANCE + (a.rebalanceRequired() ? "required" : "evaluated"),
                RebalanceEvaluated.TYPE, e.getTrigger(), event);
        return Optional.of(toResponse(e, drifts, proposal));
    }

    @Transactional(readOnly = true)
    public List<EvaluationResponse> evaluations(Long accountId) {
        return evaluations.findTop50ByAccountIdOrderByIdDesc(accountId).stream()
                .map(e -> toResponse(e, read(e.getDriftsJson(), new TypeReference<>() { }),
                        read(e.getProposalJson(), new TypeReference<>() { })))
                .toList();
    }

    // ------------------------------------------------------------------ helpers

    private record Context(ModelPortfolioEntity model, DriftCalculator.Model spec, BigDecimal cash,
                           Map<String, DriftCalculator.Holding> holdings) {
    }

    private Context context(Long accountId) {
        AccountModelEntity link = accountModels.findById(accountId).orElseThrow(() ->
                new PortfolioException(HttpStatus.NOT_FOUND, "MODEL_NOT_ASSIGNED",
                        "Account " + accountId + " has no model portfolio"));
        ModelPortfolioEntity model = model(link.getModelId());
        Map<String, BigDecimal> targets = new LinkedHashMap<>();
        model.getAllocations().forEach(al -> targets.put(al.getAssetCode(), al.getTargetPct()));
        DriftCalculator.Model spec = new DriftCalculator.Model(targets, model.getCashTargetPct(),
                model.getAbsoluteBandPp(), model.getRelativeBandPct(), model.getMinTradeNotional());

        List<PositionEntity> held = positions.findByAccountIdOrderByAssetCode(accountId);
        Set<String> codes = new HashSet<>(targets.keySet());
        held.forEach(pos -> codes.add(pos.getAssetCode()));
        Map<String, AssetEntity> assetByCode = assets.findAllById(codes).stream()
                .collect(Collectors.toMap(AssetEntity::getCode, Function.identity()));

        BigDecimal cash = BigDecimal.ZERO;
        Map<String, DriftCalculator.Holding> holdings = new LinkedHashMap<>();
        Map<String, BigDecimal> quantities = held.stream()
                .collect(Collectors.toMap(PositionEntity::getAssetCode, PositionEntity::getQuantity));
        for (String code : new TreeSet<>(codes)) {
            AssetEntity asset = assetByCode.get(code);
            BigDecimal qty = quantities.getOrDefault(code, BigDecimal.ZERO);
            if (asset == null || !BASE_CURRENCY.equals(asset.getCurrency())) {
                continue;
            }
            if (asset.getType() == AssetType.CASH) {
                cash = cash.add(qty);
                continue;
            }
            if (qty.signum() == 0 && !targets.containsKey(code)) {
                continue;
            }
            boolean tradable = asset.isTransferable() && asset.getLastPrice() != null
                    && asset.getLastPrice().signum() > 0;
            holdings.put(code, new DriftCalculator.Holding(code, qty, asset.getLastPrice(), tradable));
        }
        return new Context(model, spec, cash, holdings);
    }

    private void apply(ModelPortfolioEntity model, ModelRequest request) {
        BigDecimal sum = request.cashTargetPct();
        Set<String> seen = new HashSet<>();
        for (Allocation a : request.allocations()) {
            String code = a.assetCode().trim().toUpperCase(Locale.ROOT);
            if (!seen.add(code)) {
                throw invalid("Asset " + code + " appears twice");
            }
            AssetEntity asset = assets.findById(code).orElseThrow(() -> invalid("Asset " + code + " not found"));
            if (asset.getType() != AssetType.SECURITY) {
                throw invalid(code + " is cash; use cashTargetPct for the cash share");
            }
            sum = sum.add(a.targetPct());
        }
        if (sum.compareTo(DriftCalculator.HUNDRED) != 0) {
            throw invalid("Targets plus cash must add up to 100, got " + sum.stripTrailingZeros().toPlainString());
        }
        model.setName(request.name().trim());
        model.setCashTargetPct(request.cashTargetPct());
        model.setAbsoluteBandPp(request.absoluteBandPp() == null ? DEFAULT_ABSOLUTE_BAND : request.absoluteBandPp());
        model.setRelativeBandPct(request.relativeBandPct() == null ? DEFAULT_RELATIVE_BAND : request.relativeBandPct());
        model.setMinTradeNotional(request.minTradeNotional() == null ? BigDecimal.ONE : request.minTradeNotional());
        model.setUpdatedAt(clock.instant());
        for (Allocation a : request.allocations()) {
            model.getAllocations().add(new ModelAllocationEntity(model, a.assetCode().trim().toUpperCase(Locale.ROOT),
                    a.targetPct()));
        }
    }

    private ModelPortfolioEntity model(Long id) {
        return models.findById(id).orElseThrow(() ->
                new PortfolioException(HttpStatus.NOT_FOUND, "MODEL_NOT_FOUND", "Model portfolio " + id + " not found"));
    }

    private static PortfolioException invalid(String message) {
        return new PortfolioException(HttpStatus.BAD_REQUEST, "INVALID_MODEL", message);
    }

    private static ModelResponse toResponse(ModelPortfolioEntity m) {
        return new ModelResponse(m.getId(), m.getName(), m.getCashTargetPct(), m.getAbsoluteBandPp(),
                m.getRelativeBandPct(), m.getMinTradeNotional(),
                m.getAllocations().stream().map(a -> new Allocation(a.getAssetCode(), a.getTargetPct())).toList());
    }

    private DriftResponse toDrift(Long accountId, ModelPortfolioEntity model, DriftCalculator.Analysis a) {
        return new DriftResponse(accountId, model.getId(), model.getName(), a.totalValue(), a.cash(), a.cashPct(),
                model.getCashTargetPct(), a.rebalanceRequired(), a.maxAbsoluteDriftPp(), a.rows(), clock.instant());
    }

    private static EvaluationResponse toResponse(RebalanceEvaluationEntity e, List<RebalanceEvaluated.Drift> drifts,
                                                 List<RebalanceEvaluated.ProposedTrade> proposal) {
        return new EvaluationResponse(e.getId(), e.getAccountId(), e.getModelId(), e.getModelName(), e.getTrigger(),
                e.isRebalanceRequired(), e.getMaxAbsoluteDriftPp(), e.getTotalValue(), drifts, proposal,
                e.getEvaluatedAt());
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private <T> T read(String json, TypeReference<T> type) {
        try {
            return mapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
