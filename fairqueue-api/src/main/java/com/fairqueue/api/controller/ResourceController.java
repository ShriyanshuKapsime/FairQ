package com.fairqueue.api.controller;

import com.fairqueue.api.dto.ApiDtos.RegisterResourceBody;
import com.fairqueue.api.dto.ApiDtos.ResourceAvailabilityDto;
import com.fairqueue.api.dto.ApiDtos.ResourceStatusUpdateBody;
import com.fairqueue.api.dto.ApiDtos.ServiceResourceDto;
import com.fairqueue.api.dto.DtoMapper;
import com.fairqueue.api.error.ResourceNotFoundException;
import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for registering {@link ServiceResource}s, checking availability,
 * and toggling {@code AVAILABLE} / {@code OFFLINE} status.
 */
@RestController
@RequestMapping("/api/v1/resources")
public class ResourceController {

    public record ResourcesListResponse(List<ServiceResourceDto> resources) {
    }

    private final FairQueueApplicationService appService;

    public ResourceController(FairQueueApplicationService appService) {
        this.appService = appService;
    }

    @GetMapping
    public ResourcesListResponse listResources() {
        List<ServiceResourceDto> items = appService.getSnapshot().getResources().stream()
                .map(DtoMapper::toResourceDto)
                .toList();
        return new ResourcesListResponse(items);
    }

    @GetMapping("/availability")
    public ResourceAvailabilityDto availability() {
        QueueSnapshot snapshot = appService.getSnapshot();
        List<ServiceResource> all = snapshot.getResources();
        int available = 0;
        int busy = 0;
        int offline = 0;
        for (ServiceResource r : all) {
            if (r.getStatus() == ResourceStatus.AVAILABLE) {
                available++;
            } else if (r.getStatus() == ResourceStatus.BUSY) {
                busy++;
            } else if (r.getStatus() == ResourceStatus.OFFLINE) {
                offline++;
            }
        }
        List<String> availableIds = all.stream()
                .filter(r -> r.getStatus() == ResourceStatus.AVAILABLE)
                .map(ServiceResource::getResourceId)
                .toList();
        return new ResourceAvailabilityDto(all.size(), available, busy, offline, availableIds);
    }

    @PostMapping
    public ResponseEntity<ServiceResourceDto> registerResource(@Valid @RequestBody RegisterResourceBody body) {
        ServiceResource created = body.capabilities() != null
                ? appService.registerResource(body.resourceId(), body.displayName(), body.capabilities())
                : appService.registerResource(body.resourceId(), body.displayName(), body.rawCapabilities());
        return ResponseEntity.status(HttpStatus.CREATED).body(DtoMapper.toResourceDto(created));
    }

    @GetMapping("/{id}")
    public ServiceResourceDto getResource(@PathVariable("id") String resourceId) {
        ServiceResource found = appService.getSnapshot().getResources().stream()
                .filter(r -> r.getResourceId().equals(resourceId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Unknown resource ID: '" + resourceId + "'"));
        return DtoMapper.toResourceDto(found);
    }

    @PutMapping("/{id}/status")
    public ServiceResourceDto updateStatus(
            @PathVariable("id") String resourceId,
            @Valid @RequestBody ResourceStatusUpdateBody body) {
        if (body.status() == ResourceStatus.BUSY) {
            throw new IllegalStateException(
                    "Cannot manually set resource '" + resourceId + "' to BUSY; use allocation and startService.");
        }
        ServiceResource updated = appService.setResourceStatus(resourceId, body.status());
        return DtoMapper.toResourceDto(updated);
    }
}
