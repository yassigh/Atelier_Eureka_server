package esprit.canditature.service;

import esprit.canditature.dto.*;
import esprit.canditature.entity.Application;
import esprit.canditature.exception.BadRequestException;
import esprit.canditature.exception.ConflictException;
import esprit.canditature.exception.ResourceNotFoundException;
import esprit.canditature.feignClient.CandidatClient;
import esprit.canditature.feignClient.JobClient;
import esprit.canditature.repository.ApplicationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ApplicationService {

    private final ApplicationRepository applicationRepository;
    private final CandidatClient candidatClient;
    private final JobClient jobClient;

    public ApplicationService(ApplicationRepository applicationRepository,
                              CandidatClient candidatClient,
                              JobClient jobClient) {
        this.applicationRepository = applicationRepository;
        this.candidatClient = candidatClient;
        this.jobClient = jobClient;
    }

    public List<ApplicationResponse> findAll(Long candidateId, Long jobId) {
        List<Application> applications;
        if (candidateId != null && jobId != null) {
            applications = applicationRepository.findByCandidateIdAndJobId(candidateId, jobId);
        } else if (candidateId != null) {
            applications = applicationRepository.findByCandidateId(candidateId);
        } else if (jobId != null) {
            applications = applicationRepository.findByJobId(jobId);
        } else {
            applications = applicationRepository.findAll();
        }
        return applications.stream().map(this::toResponse).toList();
    }

    public CandidatureResponse findById(Long id) {
        Application application = getApplicationOrThrow(id);
        Candidate candidate = candidatClient.findById(application.getCandidateId());
        JobResponse job = jobClient.findById(application.getJobId());
        return toCandidatureResponse(application, candidate, job);
    }

    @Transactional
    public CandidatureResponse create(CandidatureRequest request) {
        // Règle 5 : applicationDate ne peut pas être dans le futur
        LocalDate effectiveDate = request.applicationDate() != null ? request.applicationDate() : LocalDate.now();
        validateDateNotInFuture(effectiveDate);

        // Règle 1 : le candidat doit exister (404 sinon via FeignException.NotFound)
        Candidate candidate = candidatClient.findById(request.candidateId());

        // Règle 2 : le job doit exister (404 sinon via FeignException.NotFound)
        JobResponse job = jobClient.findById(request.jobId());

        // Règle 3 : le job doit être disponible (409 sinon)
        if (!Boolean.TRUE.equals(job.available())) {
            throw new ConflictException("Job with id " + request.jobId() + " is not available");
        }

        // Règle 4 : un candidat ne peut postuler qu'une seule fois au même job (409 sinon)
        if (applicationRepository.existsByCandidateIdAndJobId(request.candidateId(), request.jobId())) {
            throw new ConflictException(
                    "Candidate " + request.candidateId() + " has already applied to job " + request.jobId());
        }

        Application saved = applicationRepository.save(
                new Application(request.candidateId(), request.jobId(), request.motivation().trim(), effectiveDate)
        );
        return toCandidatureResponse(saved, candidate, job);
    }

    @Transactional
    public ApplicationResponse update(Long id, ApplicationUpdateRequest request) {
        Application application = getApplicationOrThrow(id);

        if (request.motivation() != null) {
            if (request.motivation().isBlank()) {
                throw new BadRequestException("motivation must not be blank");
            }
            application.setMotivation(request.motivation().trim());
        }

        if (request.applicationDate() != null) {
            validateDateNotInFuture(request.applicationDate());
            application.setApplicationDate(request.applicationDate());
        }

        Application saved = applicationRepository.save(application);
        return toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        Application application = getApplicationOrThrow(id);
        applicationRepository.delete(application);
    }

    private Application getApplicationOrThrow(Long id) {
        return applicationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Application with id " + id + " not found"));
    }

    private void validateDateNotInFuture(LocalDate date) {
        if (date.isAfter(LocalDate.now())) {
            throw new BadRequestException("applicationDate cannot be in the future");
        }
    }

    private ApplicationResponse toResponse(Application application) {
        return new ApplicationResponse(
                application.getId(),
                application.getCandidateId(),
                application.getJobId(),
                application.getMotivation(),
                application.getApplicationDate()
        );
    }

    private CandidatureResponse toCandidatureResponse(Application application, Candidate candidate, JobResponse job) {
        return new CandidatureResponse(
                application.getId(),
                application.getMotivation(),
                application.getApplicationDate(),
                candidate,
                job
        );
    }
}
