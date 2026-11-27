package com.palm.portfolio;

import com.palm.portfolio.repository.PositionRepository;
import com.palm.portfolio.repository.SettlementRepository;
import com.palm.portfolio.service.SettlementFacade;
import com.palm.portfolio.service.PortfolioException;
import com.palm.portfolio.service.PositionService;
import com.palm.portfolio.web.dto.SettlementReceipt;
import com.palm.portfolio.web.dto.SettlementRequest;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ConcurrentSettlementIntegrationTest {

    private static final AtomicLong ACCOUNTS = new AtomicLong(9000);

    @Autowired
    SettlementFacade settlements;
    @Autowired
    PositionService positions;
    @Autowired
    PositionRepository positionRepository;
    @Autowired
    SettlementRepository settlementRepository;

    @RepeatedTest(3)
    void doubleSpendWithDifferentRefsSettlesOnlyOnce() throws Exception {
        long from = ACCOUNTS.incrementAndGet(), toA = ACCOUNTS.incrementAndGet(), toB = ACCOUNTS.incrementAndGet();
        positions.setQuantity(from, "USD", new BigDecimal("100"));
        String prefix = "DS-" + from + "-";

        List<Object> results = race(
                () -> settlements.settle(request(prefix + "A", from, toA, "70")),
                () -> settlements.settle(request(prefix + "B", from, toB, "70")));

        long ok = results.stream().filter(SettlementReceipt.class::isInstance).count();
        List<String> errors = results.stream().filter(PortfolioException.class::isInstance)
                .map(e -> ((PortfolioException) e).getCode()).toList();
        assertThat(ok).isEqualTo(1);
        assertThat(errors).containsExactly("INSUFFICIENT_FUNDS");
        assertThat(positionRepository.findByAccountIdAndAssetCode(from, "USD").orElseThrow().getQuantity())
                .isEqualByComparingTo("30");
    }

    @RepeatedTest(3)
    void sameRefConcurrentlyProducesOneMovement() throws Exception {
        long from = ACCOUNTS.incrementAndGet(), to = ACCOUNTS.incrementAndGet();
        positions.setQuantity(from, "USD", new BigDecimal("100"));
        String ref = "SR-" + from;

        List<Object> results = race(
                () -> settlements.settle(request(ref, from, to, "10")),
                () -> settlements.settle(request(ref, from, to, "10")));

        assertThat(results).allMatch(SettlementReceipt.class::isInstance);
        assertThat(results.stream().filter(r -> ((SettlementReceipt) r).replayed()).count()).isEqualTo(1);
        assertThat(settlementRepository.findByAccountSince(from, java.time.Instant.EPOCH)).hasSize(1);
        assertThat(positionRepository.findByAccountIdAndAssetCode(from, "USD").orElseThrow().getQuantity())
                .isEqualByComparingTo("90");
        assertThat(positionRepository.findByAccountIdAndAssetCode(to, "USD").orElseThrow().getQuantity())
                .isEqualByComparingTo("10");
    }

    private static SettlementRequest request(String ref, long from, long to, String quantity) {
        return new SettlementRequest(ref, from, to, "USD", new BigDecimal(quantity), "STANDARD");
    }

    /** Starts both calls at the same moment; returns each result or the exception it threw. */
    private static List<Object> race(Callable<Object> a, Callable<Object> b) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> task : List.of(a, b)) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        return task.call();
                    } catch (PortfolioException e) {
                        return e;
                    }
                }));
            }
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> f : futures) {
                results.add(f.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
