package com.fairqueue;

import com.fairqueue.core.ahp.WeightProfile;
import com.fairqueue.core.algorithm.FairQueuePolicy;
import com.fairqueue.core.config.LeastUtilizedCompatiblePolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.engine.DefaultQueueEngine;
import com.fairqueue.core.engine.QueueEngine;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Concurrency stress tests ensuring {@link DefaultQueueEngine} prevents duplicate request
 * assignments and double resource allocations under concurrent registration and processing.
 */
class ConcurrencyTest {

    @Test
    void concurrentRegistrationAllocationAndCompletionNeverDoubleAllocates() throws Exception {
        QueueProfile profile = QueueProfile.builder("concurrent-afas", "1.0", "Concurrency Test")
                .weightProfile(WeightProfile.of("w", "1.0", "Balanced", 0.4, 0.3, 0.3, Instant.EPOCH, true))
                .resourceSelectionPolicy(new LeastUtilizedCompatiblePolicy())
                .build();
        QueueEngine engine = new DefaultQueueEngine(profile, new FairQueuePolicy(), Clock.systemUTC());

        int resourceCount = 4;
        for (int r = 1; r <= resourceCount; r++) {
            engine.registerResource(ServiceResource.create("RES-" + r, "Worker " + r, Set.of("COMMON")));
        }

        int totalRequests = 40;
        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            // Concurrently register 40 requests from 4 threads.
            List<Callable<Void>> producers = new ArrayList<>();
            for (int t = 0; t < 4; t++) {
                int shard = t;
                producers.add(() -> {
                    startGate.await();
                    for (int i = 0; i < 10; i++) {
                        String reqId = String.format("REQ-%d-%02d", shard, i);
                        double urgency = (i % 5) * 0.2;
                        engine.register(QueueRequest.create(reqId, "Work", Set.of("COMMON"), urgency));
                    }
                    return null;
                });
            }

            // Concurrently allocate, startService, and complete requests from 4 worker threads.
            List<String> allocatedOrder = java.util.Collections.synchronizedList(new ArrayList<>());
            List<Callable<Void>> workers = new ArrayList<>();
            for (int w = 0; w < 4; w++) {
                workers.add(() -> {
                    startGate.await();
                    while (true) {
                        QueueSnapshot snap = engine.getSnapshot();
                        if (snap.getCompletedCount() == totalRequests) {
                            break;
                        }
                        AllocationResult res = engine.allocateNext();
                        if (res.isAllocated()) {
                            String reqId = res.getDecisionRecord().orElseThrow().getSelectedRequestId();
                            allocatedOrder.add(reqId);
                            engine.startService(reqId);
                            engine.complete(reqId);
                        } else {
                            Thread.yield();
                        }
                    }
                    return null;
                });
            }

            List<Future<Void>> futures = new ArrayList<>();
            for (Callable<Void> task : producers) {
                futures.add(pool.submit(task));
            }
            for (Callable<Void> task : workers) {
                futures.add(pool.submit(task));
            }

            startGate.countDown();
            for (Future<Void> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }

            QueueSnapshot finalSnapshot = engine.getSnapshot();
            assertEquals(totalRequests, finalSnapshot.getCompletedCount());
            assertEquals(totalRequests, allocatedOrder.size());
            assertEquals(totalRequests, new HashSet<>(allocatedOrder).size());
            assertEquals(resourceCount, finalSnapshot.getAvailableResourceCount());
            assertTrue(finalSnapshot.getRequests().stream()
                    .allMatch(req -> req.getStatus() == RequestStatus.COMPLETED && req.getFairnessDebt() == 0));
            assertTrue(finalSnapshot.getResources().stream()
                    .allMatch(res -> res.getStatus() == ResourceStatus.AVAILABLE));
        } finally {
            pool.shutdownNow();
        }
    }
}
