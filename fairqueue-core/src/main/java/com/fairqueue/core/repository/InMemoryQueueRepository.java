package com.fairqueue.core.repository;

import com.fairqueue.core.model.AllocationDecisionRecord;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueTimelineEvent;
import com.fairqueue.core.model.ServiceResource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory repository storing immutable snapshots of requests, resources, decision audit logs,
 * and request timeline events.
 *
 * <p>Returns unmodifiable copies so callers cannot mutate engine collections.
 */
public final class InMemoryQueueRepository implements QueueRepository {

    private final Map<String, QueueRequest> requestsById = new LinkedHashMap<>();
    private final Map<String, ServiceResource> resourcesById = new LinkedHashMap<>();
    private final Map<String, String> requestCategoryIndex = new HashMap<>();
    private final LinkedList<AllocationDecisionRecord> decisionHistory = new LinkedList<>();
    private final LinkedList<QueueTimelineEvent> timelineEvents = new LinkedList<>();

    @Override
    public void saveRequest(QueueRequest request) {
        requestsById.put(request.getRequestId(), request);
        requestCategoryIndex.put(request.getRequestId(), request.getServiceCategory());
    }

    @Override
    public Optional<QueueRequest> findRequestById(String requestId) {
        return Optional.ofNullable(requestsById.get(requestId));
    }

    @Override
    public boolean containsRequest(String requestId) {
        return requestsById.containsKey(requestId);
    }

    @Override
    public List<QueueRequest> findAllRequests() {
        return List.copyOf(new ArrayList<>(requestsById.values()));
    }

    @Override
    public void saveResource(ServiceResource resource) {
        resourcesById.put(resource.getResourceId(), resource);
    }

    @Override
    public Optional<ServiceResource> findResourceById(String resourceId) {
        return Optional.ofNullable(resourcesById.get(resourceId));
    }

    @Override
    public boolean containsResource(String resourceId) {
        return resourcesById.containsKey(resourceId);
    }

    @Override
    public List<ServiceResource> findAllResources() {
        return List.copyOf(new ArrayList<>(resourcesById.values()));
    }

    @Override
    public void appendDecisionRecord(AllocationDecisionRecord record) {
        decisionHistory.addLast(record);
    }

    @Override
    public List<AllocationDecisionRecord> findAllDecisionRecords() {
        return List.copyOf(decisionHistory);
    }

    @Override
    public void appendTimelineEvent(QueueTimelineEvent event) {
        timelineEvents.addLast(event);
    }

    @Override
    public List<QueueTimelineEvent> findAllTimelineEvents() {
        return List.copyOf(timelineEvents);
    }

    @Override
    public void clear() {
        requestsById.clear();
        resourcesById.clear();
        requestCategoryIndex.clear();
        decisionHistory.clear();
        timelineEvents.clear();
    }
}
