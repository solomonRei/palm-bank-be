package com.palm.portfolio.v3;

import com.palm.portfolio.rebalance.DriftCalculator;
import com.palm.portfolio.rebalance.DriftCalculator.Holding;
import com.palm.portfolio.rebalance.DriftCalculator.Model;
import com.palm.portfolio.rebalance.DriftCalculator.Proposal;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DriftCalculatorTest {

    private static final BigDecimal ABS = new BigDecimal("5");
    private static final BigDecimal REL = new BigDecimal("25");

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    private static Model model(BigDecimal min, Object... targets) {
        Map<String, BigDecimal> t = new LinkedHashMap<>();
        for (int i = 0; i < targets.length; i += 2) {
            t.put((String) targets[i], d((String) targets[i + 1]));
        }
        BigDecimal cash = BigDecimal.valueOf(100).subtract(t.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        return new Model(t, cash, ABS, REL, min);
    }

    @Test
    void fiveTwentyFiveBandForALargeTarget() {
        // target 40 %: min(5 pp, 25 % × 40 = 10 pp) = 5 pp → corridor 35–45 %
        assertThat(DriftCalculator.band(d("40"), ABS, REL)).isEqualByComparingTo("5");
        assertThat(DriftCalculator.isOutsideBand(d("40"), d("44.9"), ABS, REL)).isFalse();
        assertThat(DriftCalculator.isOutsideBand(d("40"), d("45.1"), ABS, REL)).isTrue();
        assertThat(DriftCalculator.isOutsideBand(d("40"), d("35.0"), ABS, REL)).isFalse();
        assertThat(DriftCalculator.isOutsideBand(d("40"), d("34.9"), ABS, REL)).isTrue();
    }

    @Test
    void fiveTwentyFiveBandForASmallTarget() {
        // target 10 %: min(5 pp, 25 % × 10 = 2.5 pp) = 2.5 pp → corridor 7.5–12.5 %
        assertThat(DriftCalculator.band(d("10"), ABS, REL)).isEqualByComparingTo("2.5");
        assertThat(DriftCalculator.isOutsideBand(d("10"), d("12.4"), ABS, REL)).isFalse();
        assertThat(DriftCalculator.isOutsideBand(d("10"), d("12.6"), ABS, REL)).isTrue();
        assertThat(DriftCalculator.isOutsideBand(d("10"), d("7.4"), ABS, REL)).isTrue();
    }

    @Test
    void holdingOutsideTheModelIsOverweight() {
        Model m = model(BigDecimal.ONE, "A", "95");
        Map<String, Holding> h = new LinkedHashMap<>();
        h.put("A", new Holding("A", d("95"), d("100"), true));
        h.put("X", new Holding("X", d("1"), d("10"), true));
        DriftCalculator.Analysis a = DriftCalculator.analyze(m, d("490"), h);
        assertThat(a.totalValue()).isEqualByComparingTo("10000");
        assertThat(a.rebalanceRequired()).isTrue();
        assertThat(a.rows()).filteredOn(r -> r.assetCode().equals("X"))
                .singleElement().satisfies(r -> {
                    assertThat(r.targetPct()).isEqualByComparingTo("0");
                    assertThat(r.actualPct()).isEqualByComparingTo("0.1");
                    assertThat(r.outsideBand()).isTrue();
                });
    }

    @Test
    void proposalSellsBeforeBuysAndKeepsTheCashBuffer() {
        // A 60 / B 35 / cash 5; A = 5 000, B = 15 000, no cash → total 20 000
        Model m = model(BigDecimal.ONE, "A", "60", "B", "35");
        Map<String, Holding> h = new LinkedHashMap<>();
        h.put("A", new Holding("A", d("50"), d("100"), true));
        h.put("B", new Holding("B", d("300"), d("50"), true));
        Proposal p = DriftCalculator.propose(m, BigDecimal.ZERO, h);

        assertThat(p.analysis().rebalanceRequired()).isTrue();
        assertThat(p.trades()).extracting(DriftCalculator.Trade::side).containsExactly("SELL", "BUY");
        assertThat(p.trades().get(0)).satisfies(t -> {
            assertThat(t.assetCode()).isEqualTo("B");
            assertThat(t.quantity()).isEqualByComparingTo("160");   // 15 000 − 7 000 = 8 000 / 50
            assertThat(t.notional()).isEqualByComparingTo("8000");
        });
        assertThat(p.trades().get(1)).satisfies(t -> {
            assertThat(t.assetCode()).isEqualTo("A");
            assertThat(t.quantity()).isEqualByComparingTo("70");    // (8 000 − 1 000 buffer) / 100
        });
        assertThat(p.cashBuffer()).isEqualByComparingTo("1000");
        assertThat(p.cashAfter()).isEqualByComparingTo("1000");
    }

    @Test
    void tradesBelowMinimumNotionalOrOneShareAreSkippedWithAReason() {
        // A 50 / B 45 / cash 5, min trade 150
        Model m = model(d("150"), "A", "50", "B", "45");
        Map<String, Holding> h = new LinkedHashMap<>();
        h.put("A", new Holding("A", d("100"), d("100"), true));   // 10 000 = target
        h.put("B", new Holding("B", d("182"), d("50"), true));    // 9 100, 100 over target → SELL 2 = 100 < 150
        h.put("Z", new Holding("Z", d("1"), d("30"), true));      // outside the model, 30 < 150
        h.put("H", new Holding("H", d("3"), d("10"), false));     // halted: cannot be sold
        Proposal p = DriftCalculator.propose(m, d("840"), h);

        assertThat(p.trades()).isEmpty();
        assertThat(p.skipped()).extracting(DriftCalculator.Skipped::assetCode, DriftCalculator.Skipped::reason)
                .contains(org.assertj.core.groups.Tuple.tuple("B", "BELOW_MIN_TRADE_NOTIONAL"),
                        org.assertj.core.groups.Tuple.tuple("Z", "BELOW_MIN_TRADE_NOTIONAL"),
                        org.assertj.core.groups.Tuple.tuple("H", "ASSET_NOT_TRADABLE"));
    }
}
