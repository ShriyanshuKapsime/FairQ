package com.fairqueue.api.controller;

import com.fairqueue.api.dto.ApiDtos.AllocationDecisionRecordDto;
import com.fairqueue.api.dto.ApiDtos.AllocationResultDto;
import com.fairqueue.api.dto.ApiDtos.QueueTimelineEventDto;
import com.fairqueue.api.dto.DtoMapper;
import com.fairqueue.api.error.ResourceNotFoundException;
import com.fairqueue.api.service.IdempotencyCache;
import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.core.model.AllocationDecisionRecord;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.QueueTimelineEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * REST endpoints for atomic {@code allocateNext()} execution, decision audit history,
 * and per-request fairness timeline inspection.
 */
@RestController
@RequestMapping("/api/v1")
public class AllocationAndTimelineController {

    public record DecisionHistoryResponse(List<AllocationDecisionRecordDto> decisions) {
    }

    public record TimelineEventsResponse(List<QueueTimelineEventDto> events) {
    }

    private final FairQueueApplicationService appService;
    private final IdempotencyCache idempotencyCache;

    public AllocationAndTimelineController(
            FairQueueApplicationService appService,
            IdempotencyCache idempotencyCache) {
        this.appService = appService;
        this.idempotencyCache = idempotencyCache;
    }

    @PostMapping("/allocations/next")
    public AllocationResultDto allocateNext(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<AllocationResultDto> cached =
                    idempotencyCache.getIfFresh(idempotencyKey, AllocationResultDto.class);
            if (cached.isPresent()) {
                return cached.get();
            }
        }
        AllocationResult result = appService.allocateNext();
        AllocationResultDto dto = DtoMapper.toAllocationResultDto(result);
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            idempotencyCache.put(idempotencyKey, dto);
        }
        return dto;
    }

    @GetMapping("/allocations/history")
    public DecisionHistoryResponse decisionHistory() {
        List<AllocationDecisionRecordDto> decisions = appService.getSnapshot().getDecisionHistory().stream()
                .sorted(Comparator.comparingLong(AllocationDecisionRecord::getOpportunityNumber).reversed())
                .map(DtoMapper::toDecisionRecordDto)
                .toList();
        return new DecisionHistoryResponse(decisions);
    }

    @GetMapping("/allocations/{opportunityNumber}")
    public AllocationDecisionRecordDto decisionByOpportunity(
            @PathVariable("opportunityNumber") long opportunityNumber) {
        AllocationDecisionRecord record = appService.getDecisionByOpportunity(opportunityNumber)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Allocation decision not found for opportunity #" + opportunityNumber));
        return DtoMapper.toDecisionRecordDto(record);
    }

    @GetMapping("/timeline/events")
    public TimelineEventsResponse timelineEvents(
            @RequestParam(name = "requestId", required = false) String requestId) {
        QueueSnapshot snapshot = appService.getSnapshot();
        List<QueueTimelineEvent> raw = (requestId == null || requestId.isBlank())
                ? snapshot.getTimelineEvents()
                : snapshot.getTimelineEventsForRequest(requestId.trim());
        List<QueueTimelineEventDto> items = raw.stream()
                .map(DtoMapper::toTimelineEventDto)
                .toList();
        return new TimelineEventsResponse(items);
    }
}
