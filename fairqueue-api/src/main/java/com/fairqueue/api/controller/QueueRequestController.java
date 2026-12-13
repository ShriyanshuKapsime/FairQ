package com.fairqueue.api.controller;

import com.fairqueue.api.dto.ApiDtos.QueueRequestDto;
import com.fairqueue.api.dto.ApiDtos.RegisterRequestBody;
import com.fairqueue.api.dto.DtoMapper;
import com.fairqueue.api.error.ResourceNotFoundException;
import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.RequestStatus;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * REST endpoints for registering and retrieving {@link QueueRequest} entries
 * through {@link FairQueueApplicationService}.
 */
@RestController
@RequestMapping("/api/v1/queue")
public class QueueRequestController {

    public record QueueRequestsResponse(
            Instant capturedAt,
            List<QueueRequestDto> requests) {
    }

    private final FairQueueApplicationService appService;

    public QueueRequestController(FairQueueApplicationService appService) {
        this.appService = appService;
    }

    @GetMapping("/requests")
    public QueueRequestsResponse listRequests(
            @RequestParam(name = "status", defaultValue = "ALL") String statusFilter,
            @RequestParam(name = "q", defaultValue = "") String query) {
        RequestStatus targetStatus = parseStatusFilter(statusFilter);
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        QueueSnapshot snapshot = appService.getSnapshot();
        List<QueueRequestDto> items = snapshot.getRequests().stream()
                .filter(req -> targetStatus == null || req.getStatus() == targetStatus)
                .filter(req -> matchesQuery(req, needle))
                .map(req -> DtoMapper.toRequestDto(
                        req,
                        snapshot.getCapturedAt(),
                        appService.calculateAgingPreview(req, snapshot)))
                .toList();

        return new QueueRequestsResponse(snapshot.getCapturedAt(), items);
    }

    @PostMapping("/requests")
    public ResponseEntity<QueueRequestDto> registerRequest(@Valid @RequestBody RegisterRequestBody body) {
        QueueRequest created = body.requiredCapabilities() != null
                ? appService.registerRequest(
                body.requestId(),
                body.serviceCategory(),
                body.label(),
                body.requiredCapabilities(),
                body.normalizedUrgency())
                : appService.registerRequest(
                body.requestId(),
                body.serviceCategory(),
                body.label(),
                body.rawCapabilities(),
                body.normalizedUrgency());

        QueueSnapshot snapshot = appService.getSnapshot();
        double agingPreview = appService.calculateAgingPreview(created, snapshot);
        QueueRequestDto dto = DtoMapper.toRequestDto(created, snapshot.getCapturedAt(), agingPreview);
        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @GetMapping("/requests/{id}")
    public QueueRequestDto getRequest(@PathVariable("id") String requestId) {
        QueueSnapshot snapshot = appService.getSnapshot();
        QueueRequest found = snapshot.getRequests().stream()
                .filter(r -> r.getRequestId().equals(requestId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Unknown request ID: '" + requestId + "'"));
        return DtoMapper.toRequestDto(
                found,
                snapshot.getCapturedAt(),
                appService.calculateAgingPreview(found, snapshot));
    }

    @PostMapping("/requests/{id}/start")
    public QueueRequestDto startService(@PathVariable("id") String requestId) {
        return toDto(appService.startService(requestId));
    }

    @PostMapping("/requests/{id}/complete")
    public QueueRequestDto completeRequest(@PathVariable("id") String requestId) {
        return toDto(appService.completeRequest(requestId));
    }

    @PostMapping("/requests/{id}/cancel")
    public QueueRequestDto cancelRequest(@PathVariable("id") String requestId) {
        return toDto(appService.cancelRequest(requestId));
    }

    @PostMapping("/requests/{id}/expire")
    public QueueRequestDto expireRequest(@PathVariable("id") String requestId) {
        return toDto(appService.expireRequest(requestId));
    }

    private QueueRequestDto toDto(QueueRequest req) {
        QueueSnapshot snapshot = appService.getSnapshot();
        return DtoMapper.toRequestDto(
                req,
                snapshot.getCapturedAt(),
                appService.calculateAgingPreview(req, snapshot));
    }

    private static RequestStatus parseStatusFilter(String raw) {
        if (raw == null || raw.isBlank() || "ALL".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        try {
            return RequestStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported request status filter: '" + raw + "'");
        }
    }

    private static boolean matchesQuery(QueueRequest req, String needle) {
        if (needle.isEmpty()) {
            return true;
        }
        return req.getRequestId().toLowerCase(Locale.ROOT).contains(needle)
                || req.getLabel().toLowerCase(Locale.ROOT).contains(needle)
                || req.getServiceCategory().toLowerCase(Locale.ROOT).contains(needle);
    }
}
