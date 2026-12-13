package com.fairqueue;

import com.fairqueue.core.integration.DomainProfile;
import com.fairqueue.core.integration.DomainRequestSpec;
import com.fairqueue.core.integration.DomainUrgencyResult;
import com.fairqueue.core.model.AllocationOutcome;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.RequestStatus;
import com.fairqueue.demo.domain.BankingDomainAdapter;
import com.fairqueue.demo.domain.DomainProfileCatalog;
import com.fairqueue.demo.domain.EducationDomainAdapter;
import com.fairqueue.demo.domain.GovernmentDomainAdapter;
import com.fairqueue.demo.domain.HospitalDomainAdapter;
import com.fairqueue.demo.state.ApplicationSession;
import com.fairqueue.simulation.persistence.FairQueueDataStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies all four multi-domain adapters, capability enforcement, domain execution on the
 * single shared engine, and isolation when switching domains.
 */
class DomainAdaptersAndSwitchingTest {

    @Test
    void allFourDomainsLoadTranslateAndExecuteOnSharedEngine(@TempDir Path tempDir) {
        List<DomainProfile> domains = DomainProfileCatalog.listDefaultProfiles();
        assertEquals(4, domains.size());

        List<String> ids = domains.stream().map(DomainProfile::getDomainId).toList();
        assertTrue(ids.containsAll(List.of(
                HospitalDomainAdapter.DOMAIN_ID,
                BankingDomainAdapter.DOMAIN_ID,
                EducationDomainAdapter.DOMAIN_ID,
                GovernmentDomainAdapter.DOMAIN_ID)));

        ApplicationSession session = new ApplicationSession(new FairQueueDataStore(tempDir));
        try {
            for (DomainProfile domain : domains) {
                session.switchDomain(domain, true);
                QueueSnapshot snap = session.getSnapshot();
                assertEquals(domain.getDefaultResources().size(), snap.getTotalResourceCount());
                assertEquals(domain.getIllustrativeSampleRequests().size(), snap.getTotalRequestCount());

                // Verify every sample urgency calculation is normalized [0, 1] and explained.
                for (DomainRequestSpec spec : domain.getIllustrativeSampleRequests()) {
                    DomainUrgencyResult urg = domain.getAdapter().evaluateUrgency(spec);
                    assertTrue(urg.getNormalizedUrgency() >= 0.0 && urg.getNormalizedUrgency() <= 1.0);
                    assertFalse(urg.getExplanation().isBlank());
                    QueueRequest translated = domain.getAdapter().toQueueRequest("CHK-" + spec.requestId(), spec);
                    assertEquals(urg.getNormalizedUrgency(), translated.getNormalizedUrgency(), 1e-9);
                }

                // Allocate one request and run it through explicit lifecycle.
                AllocationResult allocated = session.allocateNext();
                assertEquals(AllocationOutcome.ALLOCATED, allocated.getOutcome());
                String winnerId = allocated.getDecisionRecord().orElseThrow().getSelectedRequestId();
                session.startService(winnerId);
                session.completeRequest(winnerId);
                assertEquals(RequestStatus.COMPLETED, session.getSnapshot().getRequests().stream()
                        .filter(r -> r.getRequestId().equals(winnerId))
                        .findFirst().orElseThrow().getStatus());
            }
        } finally {
            session.shutdown();
        }
    }

    @Test
    void domainSwitchingPreventsStateLeakageAndEnforcesHardCapabilityConstraints(@TempDir Path tempDir) {
        ApplicationSession session = new ApplicationSession(new FairQueueDataStore(tempDir));
        try {
            DomainProfile healthcare = DomainProfileCatalog.createDefaultRegistry()
                    .requireById(HospitalDomainAdapter.DOMAIN_ID);
            session.switchDomain(healthcare, true);

            assertTrue(session.getSnapshot().getRequests().stream()
                    .anyMatch(r -> r.getRequestId().startsWith("PAT-")));

            // Switch to Banking WITHOUT loading sample -> old Hospital requests/resources must be gone.
            DomainProfile banking = DomainProfileCatalog.createDefaultRegistry()
                    .requireById(BankingDomainAdapter.DOMAIN_ID);
            session.switchDomain(banking, false);

            QueueSnapshot afterSwitch = session.getSnapshot();
            assertEquals(0, afterSwitch.getTotalRequestCount());
            assertEquals(0, afterSwitch.getTotalResourceCount());
            assertEquals(0, afterSwitch.getDecisionHistory().size());
            assertEquals(0, afterSwitch.getTimelineEvents().size());

            // Register only GENERAL_COUNTER, submit LOAN_SPECIALIST request -> must NOT allocate.
            session.registerResource("BNK-G1", "General Desk", "GENERAL_COUNTER");
            session.registerRequest("BNK-LOAN", "Priority customer service", "Loan Query", "LOAN_SPECIALIST", 0.90);
            AllocationResult blocked = session.allocateNext();
            assertEquals(AllocationOutcome.NO_COMPATIBLE_RESOURCE, blocked.getOutcome());
            assertEquals(Set.of("BNK-LOAN"), Set.copyOf(blocked.getIneligibleWaitingRequestIds()));
        } finally {
            session.shutdown();
        }
    }
}
