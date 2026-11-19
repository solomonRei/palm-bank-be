package com.palm.transactions;

import com.palm.common.exceptions.BusinessException;
import com.palm.common.exceptions.ErrorCode;
import com.palm.domain.TransferEligibilityFacade;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
class ConcurrentExecutionIntegrationTest extends ApiTestSupport {

    @Autowired
    private TransferEligibilityFacade facade;

    @Test
    void parallelExecutionsOfOneTransferMoveTheAssetOnlyOnce() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "100");
        long id = createTransfer(from, to, "USD", "30");
        check(id);

        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<String>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<String> task = () -> {
                start.await();
                try {
                    return facade.execute(id, null).executed() ? "EXECUTED" : "NOT_EXECUTED";
                } catch (BusinessException e) {
                    return e.getErrorCode().name();
                } catch (RuntimeException e) {
                    return "OTHER:" + e.getClass().getSimpleName();
                }
            };
            results.add(pool.submit(task));
        }
        start.countDown();
        List<String> outcomes = new ArrayList<>();
        for (Future<String> f : results) outcomes.add(f.get());
        pool.shutdown();

        assertThat(outcomes).filteredOn("EXECUTED"::equals).hasSize(1);
        assertThat(outcomes).filteredOn(o -> !o.equals("EXECUTED"))
                .allMatch(o -> o.equals(ErrorCode.TRANSFER_ALREADY_EXECUTED.name()));
        assertThat(balance(from, "USD")).isEqualByComparingTo("70");
        assertThat(balance(to, "USD")).isEqualByComparingTo("30");
    }

    @Test
    void twoTransfersFromTheSameAccountCannotOverdrawIt() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long a = createAccount("CURRENT", "USD");
        long b = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "100");
        long t1 = createTransfer(from, a, "USD", "70");
        long t2 = createTransfer(from, b, "USD", "70");
        check(t1);
        check(t2); // both ELIGIBLE individually

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Boolean> f1 = pool.submit(() -> { start.await(); return facade.execute(t1, null).executed(); });
        Future<Boolean> f2 = pool.submit(() -> { start.await(); return facade.execute(t2, null).executed(); });
        start.countDown();
        boolean r1 = f1.get();
        boolean r2 = f2.get();
        pool.shutdown();

        assertThat(r1 ^ r2).as("exactly one of the two executes").isTrue();
        assertThat(balance(from, "USD")).isEqualByComparingTo("30");
        assertThat(balance(a, "USD").add(balance(b, "USD"))).isEqualByComparingTo("70");
    }
}
