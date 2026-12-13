package com.fairqueue.api.controller;

import com.fairqueue.api.dto.ApiDtos.AfasSandboxBody;
import com.fairqueue.api.dto.ApiDtos.AfasSandboxResponseDto;
import com.fairqueue.api.dto.ApiDtos.ConceptsSyllabusResponseDto;
import com.fairqueue.api.dto.ApiDtos.ConceptsTopicsResponseDto;
import com.fairqueue.api.dto.ApiDtos.SourceExcerptDto;
import com.fairqueue.api.dto.ApiDtos.SyllabusModuleDto;
import com.fairqueue.api.error.ResourceNotFoundException;
import com.fairqueue.app.concepts.ConceptCatalog;
import com.fairqueue.app.concepts.SourceExcerptReader;
import com.fairqueue.app.concepts.SourceReference;
import com.fairqueue.app.concepts.SyllabusModule;
import com.fairqueue.app.concepts.WebComponentDescriptor;
import com.fairqueue.app.concepts.WebComponentRegistry;
import com.fairqueue.app.service.FairQueueApplicationService;
import com.fairqueue.core.ahp.WeightProfile;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * REST endpoints for the Concept Explorer, Java Concept Companion metadata,
 * safe repository source-code excerpt retrieval, and educational AFAS sandbox.
 */
@RestController
@RequestMapping("/api/v1/concepts")
public class ConceptsController {

    public record ComponentsResponse(List<WebComponentDescriptor> components) {
    }

    private final FairQueueApplicationService appService;
    private final SourceExcerptReader excerptReader = new SourceExcerptReader();

    public ConceptsController(FairQueueApplicationService appService) {
        this.appService = appService;
    }

    @GetMapping("/topics")
    public ConceptsTopicsResponseDto topics(@RequestParam(name = "q", defaultValue = "") String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<ConceptCatalog.ConceptTopic> filtered = ConceptCatalog.allConcepts().stream()
                .filter(t -> needle.isEmpty()
                        || t.title().toLowerCase(Locale.ROOT).contains(needle)
                        || t.category().toLowerCase(Locale.ROOT).contains(needle)
                        || t.summary().toLowerCase(Locale.ROOT).contains(needle)
                        || t.fairQueueImplementation().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
        return new ConceptsTopicsResponseDto(filtered);
    }

    @GetMapping("/syllabus")
    public ConceptsSyllabusResponseDto syllabus() {
        List<SyllabusModuleDto> modules = Arrays.stream(SyllabusModule.values())
                .map(m -> new SyllabusModuleDto(m.name(), m.getTitle()))
                .toList();
        return new ConceptsSyllabusResponseDto(modules, WebComponentRegistry.allDescriptors());
    }

    @GetMapping("/components")
    public ComponentsResponse components(@RequestParam(name = "workspace", defaultValue = "") String workspace) {
        List<WebComponentDescriptor> items = (workspace == null || workspace.isBlank())
                ? WebComponentRegistry.allDescriptors()
                : WebComponentRegistry.findByWorkspace(workspace);
        return new ComponentsResponse(items);
    }

    @GetMapping("/source")
    public SourceExcerptDto sourceExcerpt(
            @RequestParam("componentId") String componentId,
            @RequestParam(name = "index", defaultValue = "0") int index) {
        WebComponentDescriptor descriptor = WebComponentRegistry.findById(componentId)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown component ID: '" + componentId + "'"));
        List<SourceReference> refs = descriptor.sourceReferences();
        if (refs.isEmpty()) {
            throw new ResourceNotFoundException("Component '" + componentId + "' has no source references.");
        }
        if (index < 0 || index >= refs.size()) {
            throw new IllegalArgumentException(
                    "Source reference index " + index + " out of bounds (0.." + (refs.size() - 1) + ")");
        }
        SourceReference ref = refs.get(index);
        String excerpt = excerptReader.readExcerpt(ref);
        return new SourceExcerptDto(
                descriptor.componentId(),
                ref.title(),
                ref.sourceRelativePath(),
                ref.anchorSignature(),
                excerpt);
    }

    @PostMapping("/sandbox/afas")
    public AfasSandboxResponseDto afasSandbox(@Valid @RequestBody AfasSandboxBody body) {
        // Validate weights sum to 1.0 using core WeightProfile.of(...)
        WeightProfile.of("sandbox-check", "1.0", "Sandbox", body.wU(), body.wA(), body.wF(), java.time.Instant.now(), false);
        double score = appService.calculateEducationalAfasScore(
                body.u(), body.a(), body.f(), body.wU(), body.wA(), body.wF());
        double uTerm = body.wU() * body.u();
        double aTerm = body.wA() * body.a();
        double fTerm = body.wF() * body.f();
        String formula = String.format(Locale.US,
                "S = (%.2f * %.2f) + (%.2f * %.2f) + (%.2f * %.2f) = %.4f + %.4f + %.4f = %.4f",
                body.wU(), body.u(), body.wA(), body.a(), body.wF(), body.f(), uTerm, aTerm, fTerm, score);
        return new AfasSandboxResponseDto(score, uTerm, aTerm, fTerm, formula);
    }
}
