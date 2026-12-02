package esprit.canditature.controller;

import esprit.canditature.dto.*;
import esprit.canditature.feignClient.CandidatClient;
import esprit.canditature.service.ApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/mic3/candidature")
@Tag(name = "Candidatures", description = "Manage job applications using Candidat and Job microservices")
public class CandidatureController {

    private final ApplicationService applicationService;
    private final CandidatClient candidatClient;

    public CandidatureController(ApplicationService applicationService, CandidatClient candidatClient) {
        this.applicationService = applicationService;
        this.candidatClient = candidatClient;
    }

    @GetMapping("/candidat/{id}")
    @Operation(summary = "Demo endpoint: get a candidate by id via OpenFeign")
    public Candidate getCandidat(@PathVariable Long id) {
        return candidatClient.findById(id);
    }

    @GetMapping("/applications")
    @Operation(summary = "List applications", description = "Optional filters by candidateId and/or jobId")
    public List<ApplicationResponse> findAll(
            @Parameter(description = "Filter by candidate id") @RequestParam(required = false) Long candidateId,
            @Parameter(description = "Filter by job id") @RequestParam(required = false) Long jobId) {
        return applicationService.findAll(candidateId, jobId);
    }

    @GetMapping("/applications/{id}")
    @Operation(summary = "Get an enriched application by id (with candidate and job details)")
    public CandidatureResponse findById(@PathVariable Long id) {
        return applicationService.findById(id);
    }

    @PostMapping({"", "/applications"})
    @Operation(summary = "Create a job application")
    public ResponseEntity<CandidatureResponse> create(@Valid @RequestBody CandidatureRequest request) {
        CandidatureResponse created = applicationService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/mic3/candidature/applications/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/applications/{id}")
    @Operation(summary = "Update an application's motivation or date")
    public ApplicationResponse update(@PathVariable Long id,
                                      @RequestBody ApplicationUpdateRequest request) {
        return applicationService.update(id, request);
    }

    @DeleteMapping("/applications/{id}")
    @Operation(summary = "Delete an application")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        applicationService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
