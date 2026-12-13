package com.fairqueue.core.repository;

import com.fairqueue.core.model.AllocationDecisionRecord;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueTimelineEvent;
import com.fairqueue.core.model.ServiceResource;

import java.util.List;
import java.util.Optional;

/**
 * Storage abstraction for engine-managed requests, resources, decision records, and timeline events.
 */
public interface QueueRepository {

    void saveRequest(QueueRequest request);

    Optional<QueueRequest> findRequestById(String requestId);

    boolean containsRequest(String requestId);

    List<QueueRequest> findAllRequests();

    void saveResource(ServiceResource resource);

    Optional<ServiceResource> findResourceById(String resourceId);

    boolean containsResource(String resourceId);

    List<ServiceResource> findAllResources();

    void appendDecisionRecord(AllocationDecisionRecord record);

    List<AllocationDecisionRecord> findAllDecisionRecords();

    void appendTimelineEvent(QueueTimelineEvent event);

    List<QueueTimelineEvent> findAllTimelineEvents();

    void clear();
}
