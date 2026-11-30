package com.palm.portfolio.rebalance;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Pure rebalancing math (no Spring, no database), so every rule is unit-testable.
 * <p>
 * Tolerance band — the 5/25 rule (Larry Swedroe): an asset is out of band when
 * {@code |actual − target| > min(absoluteBandPp, relativeBandPct % × target)}. Target 40 % → 35–45 %;
 * target 10 % → 7.5–12.5 %. Assets held but not in the model have target 0, so any holding is out of band.
 * <p>
 * Proposal — sell overweight assets back to target first, then buy underweight ones (largest shortfall
 * first) with the cash left above the model's cash buffer; whole shares only; trades smaller than
 * {@code minTradeNotional} are skipped with a reason.
 */
public final class DriftCalculator {

    static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private DriftCalculator() {
    }

    /** Model parameters; {@code targets} by asset code, in percent. */
    public record Model(Map<String, BigDecimal> targets, BigDecimal cashTargetPct, BigDecimal absoluteBandPp,
                        BigDecimal relativeBandPct, BigDecimal minTradeNotional) {
    }

    /** One security of the account. {@code tradable} = ACTIVE with a price. */
    public record Holding(String assetCode, BigDecimal quantity, BigDecimal price, boolean tradable) {
        BigDecimal value() {
            return price == null ? BigDecimal.ZERO : quantity.multiply(price);
        }
    }

    public record Row(String assetCode, BigDecimal targetPct, BigDecimal actualPct, BigDecimal driftPp,
                      BigDecimal bandPp, boolean outsideBand, BigDecimal quantity, BigDecimal price,
                      BigDecimal marketValue) {
    }

    public record Analysis(BigDecimal totalValue, BigDecimal cash, BigDecimal cashPct, List<Row> rows,
                           boolean rebalanceRequired, BigDecimal maxAbsoluteDriftPp) {
    }

    public record Trade(String side, String assetCode, BigDecimal quantity, BigDecimal price, BigDecimal notional) {
    }

    public record Skipped(String side, String assetCode, String reason) {
    }

    public record Proposal(Analysis analysis, List<Trade> trades, List<Skipped> skipped, BigDecimal cashBuffer,
                           BigDecimal cashAfter) {
    }

    public static BigDecimal band(BigDecimal targetPct, BigDecimal absoluteBandPp, BigDecimal relativeBandPct) {
        BigDecimal relative = targetPct.multiply(relativeBandPct).divide(HUNDRED, 4, RoundingMode.HALF_UP);
        return absoluteBandPp.min(relative);
    }

    public static boolean isOutsideBand(BigDecimal targetPct, BigDecimal actualPct, BigDecimal absoluteBandPp,
                                        BigDecimal relativeBandPct) {
        return actualPct.subtract(targetPct).abs().compareTo(band(targetPct, absoluteBandPp, relativeBandPct)) > 0;
    }

    public static Analysis analyze(Model model, BigDecimal cash, Map<String, Holding> holdings) {
        Map<String, Holding> all = withModelAssets(model, holdings);
        BigDecimal total = cash;
        for (Holding h : all.values()) {
            total = total.add(h.value());
        }
        List<Row> rows = new ArrayList<>();
        BigDecimal maxDrift = BigDecimal.ZERO;
        boolean required = false;
        for (Holding h : all.values()) {
            BigDecimal target = model.targets().getOrDefault(h.assetCode(), BigDecimal.ZERO);
            BigDecimal actual = pct(h.value(), total);
            BigDecimal drift = actual.subtract(target);
            BigDecimal band = band(target, model.absoluteBandPp(), model.relativeBandPct());
            boolean outside = drift.abs().compareTo(band) > 0;
            required |= outside;
            maxDrift = maxDrift.max(drift.abs());
            rows.add(new Row(h.assetCode(), target.setScale(4, RoundingMode.HALF_UP), actual,
                    drift.setScale(4, RoundingMode.HALF_UP), band, outside, h.quantity(), h.price(),
                    h.value().setScale(2, RoundingMode.HALF_UP)));
        }
        return new Analysis(total.setScale(2, RoundingMode.HALF_UP), cash.setScale(2, RoundingMode.HALF_UP),
                pct(cash, total), rows, required, maxDrift.setScale(4, RoundingMode.HALF_UP));
    }

    public static Proposal propose(Model model, BigDecimal cash, Map<String, Holding> holdings) {
        Analysis analysis = analyze(model, cash, holdings);
        Map<String, Holding> all = withModelAssets(model, holdings);
        BigDecimal total = analysis.totalValue();
        List<Trade> trades = new ArrayList<>();
        List<Skipped> skipped = new ArrayList<>();

        // 1. SELL overweight (including everything outside the model)
        BigDecimal cashAfter = cash;
        for (Holding h : all.values()) {
            BigDecimal targetValue = targetValue(model, h.assetCode(), total);
            BigDecimal excess = h.value().subtract(targetValue);
            if (excess.signum() <= 0 || h.quantity().signum() <= 0) {
                continue;
            }
            if (!h.tradable()) {
                skipped.add(new Skipped("SELL", h.assetCode(), "ASSET_NOT_TRADABLE"));
                continue;
            }
            BigDecimal qty = excess.divide(h.price(), 0, RoundingMode.DOWN).min(h.quantity()).setScale(0, RoundingMode.DOWN);
            Trade trade = trade("SELL", h, qty, model, skipped);
            if (trade != null) {
                trades.add(trade);
                cashAfter = cashAfter.add(trade.notional());
            }
        }

        // 2. BUY underweight with the cash above the buffer, largest shortfall first
        BigDecimal buffer = total.multiply(model.cashTargetPct()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal available = cashAfter.subtract(buffer).max(BigDecimal.ZERO);
        List<Holding> under = all.values().stream()
                .filter(h -> model.targets().containsKey(h.assetCode()))
                .filter(h -> targetValue(model, h.assetCode(), total).compareTo(h.value()) > 0)
                .sorted(Comparator.comparing((Holding h) -> targetValue(model, h.assetCode(), total).subtract(h.value()))
                        .reversed().thenComparing(Holding::assetCode))
                .toList();
        for (Holding h : under) {
            if (!h.tradable()) {
                skipped.add(new Skipped("BUY", h.assetCode(), "ASSET_NOT_TRADABLE"));
                continue;
            }
            BigDecimal shortfall = targetValue(model, h.assetCode(), total).subtract(h.value());
            BigDecimal budget = shortfall.min(available);
            BigDecimal qty = budget.divide(h.price(), 0, RoundingMode.DOWN);
            if (qty.signum() == 0) {
                skipped.add(new Skipped("BUY", h.assetCode(),
                        shortfall.compareTo(h.price()) < 0 ? "LESS_THAN_ONE_SHARE" : "INSUFFICIENT_CASH"));
                continue;
            }
            Trade trade = trade("BUY", h, qty, model, skipped);
            if (trade != null) {
                trades.add(trade);
                available = available.subtract(trade.notional());
                cashAfter = cashAfter.subtract(trade.notional());
            }
        }
        return new Proposal(analysis, trades, skipped, buffer, cashAfter.setScale(2, RoundingMode.HALF_UP));
    }

    private static Trade trade(String side, Holding h, BigDecimal qty, Model model, List<Skipped> skipped) {
        if (qty.signum() == 0) {
            skipped.add(new Skipped(side, h.assetCode(), "LESS_THAN_ONE_SHARE"));
            return null;
        }
        BigDecimal notional = qty.multiply(h.price()).setScale(2, RoundingMode.HALF_UP);
        if (notional.compareTo(model.minTradeNotional()) < 0) {
            skipped.add(new Skipped(side, h.assetCode(), "BELOW_MIN_TRADE_NOTIONAL"));
            return null;
        }
        return new Trade(side, h.assetCode(), qty, h.price(), notional);
    }

    private static BigDecimal targetValue(Model model, String code, BigDecimal total) {
        return total.multiply(model.targets().getOrDefault(code, BigDecimal.ZERO)).divide(HUNDRED, 4, RoundingMode.HALF_UP);
    }

    private static BigDecimal pct(BigDecimal value, BigDecimal total) {
        return total.signum() == 0 ? BigDecimal.ZERO.setScale(4)
                : value.multiply(HUNDRED).divide(total, 4, RoundingMode.HALF_UP);
    }

    /** Holdings plus empty rows for model assets the account does not hold yet, sorted by code. */
    private static Map<String, Holding> withModelAssets(Model model, Map<String, Holding> holdings) {
        Map<String, Holding> all = new LinkedHashMap<>();
        for (String code : new TreeSet<>(union(model.targets().keySet(), holdings.keySet()))) {
            Holding h = holdings.get(code);
            all.put(code, h != null ? h : new Holding(code, BigDecimal.ZERO, null, false));
        }
        return all;
    }

    private static java.util.Set<String> union(java.util.Set<String> a, java.util.Set<String> b) {
        java.util.Set<String> u = new TreeSet<>(a);
        u.addAll(b);
        return u;
    }
}
