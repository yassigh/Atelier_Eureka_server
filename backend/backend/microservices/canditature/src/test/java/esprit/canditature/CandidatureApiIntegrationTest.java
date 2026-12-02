package esprit.canditature;

import com.fasterxml.jackson.databind.ObjectMapper;
import esprit.canditature.dto.*;
import esprit.canditature.feignClient.CandidatClient;
import esprit.canditature.feignClient.JobClient;
import esprit.canditature.repository.ApplicationRepository;
import feign.FeignException;
import feign.Request;
import feign.RetryableException;
import feign.codec.DecodeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
@AutoConfigureMockMvc
class CandidatureApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ApplicationRepository applicationRepository;

    @MockBean
    private CandidatClient candidatClient;

    @MockBean
    private JobClient jobClient;

    private Candidate sampleCandidate;
    private JobResponse availableJob;
    private JobResponse closedJob;

    @BeforeEach
    void setUp() {
        applicationRepository.deleteAll();
        Address address = new Address(1L, "Avenue Habib Bourguiba", "12B", "1001", 1L);
        sampleCandidate = new Candidate(1L, "Badia", "Abouhdid", "badia@example.com", address);
        CategoryResponse category = new CategoryResponse(1L, "IT", "Software Development");
        availableJob = new JobResponse(10L, "Java Spring Boot Developer", "Build microservices", true, LocalDate.now().minusDays(2), category);
        closedJob = new JobResponse(20L, "Closed Position", "No longer open", false, LocalDate.now().minusDays(10), category);
    }

    private Request dummyRequest(String url) {
        return Request.create(Request.HttpMethod.GET, url, Map.of(), null, StandardCharsets.UTF_8, null);
    }

    @Test
    void demoGetCandidatReturnsCandidate() throws Exception {
        when(candidatClient.findById(1L)).thenReturn(sampleCandidate);

        mockMvc.perform(get("/mic3/candidature/candidat/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstname").value("Badia"))
                .andExpect(jsonPath("$.address.zipCode").value("1001"));
    }

    @Test
    void createApplicationSuccessReturns201() throws Exception {
        when(candidatClient.findById(1L)).thenReturn(sampleCandidate);
        when(jobClient.findById(10L)).thenReturn(availableJob);

        CandidatureRequest request = new CandidatureRequest(1L, 10L, "Very motivated", null);

        mockMvc.perform(post("/mic3/candidature/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.candidate.id").value(1))
                .andExpect(jsonPath("$.job.id").value(10))
                .andExpect(jsonPath("$.job.category.name").value("IT"))
                .andExpect(jsonPath("$.motivation").value("Very motivated"))
                .andExpect(jsonPath("$.applicationDate").value(LocalDate.now().toString()));
    }

    @Test
    void createDuplicateApplicationReturns409() throws Exception {
        when(candidatClient.findById(1L)).thenReturn(sampleCandidate);
        when(jobClient.findById(10L)).thenReturn(availableJob);

        CandidatureRequest request = new CandidatureRequest(1L, 10L, "First apply", LocalDate.now());

        mockMvc.perform(post("/mic3/candidature")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/mic3/candidature/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    void createApplicationForUnavailableJobReturns409() throws Exception {
        when(candidatClient.findById(1L)).thenReturn(sampleCandidate);
        when(jobClient.findById(20L)).thenReturn(closedJob);

        CandidatureRequest request = new CandidatureRequest(1L, 20L, "Please hire me", LocalDate.now());

        mockMvc.perform(post("/mic3/candidature/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    void createApplicationWithMissingCandidateReturns404() throws Exception {
        Request req = dummyRequest("http://CANDIDAT/candidates/999");
        when(candidatClient.findById(999L))
                .thenThrow(new FeignException.NotFound("Not Found", req, null, Collections.emptyMap()));

        CandidatureRequest request = new CandidatureRequest(999L, 10L, "Motivation", LocalDate.now());

        mockMvc.perform(post("/mic3/candidature/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    @Test
    void createApplicationWithMissingJobReturns404() throws Exception {
        when(candidatClient.findById(1L)).thenReturn(sampleCandidate);
        Request req = dummyRequest("http://JOB/api/jobs/999");
        when(jobClient.findById(999L))
                .thenThrow(new FeignException.NotFound("Not Found", req, null, Collections.emptyMap()));

        CandidatureRequest request = new CandidatureRequest(1L, 999L, "Motivation", LocalDate.now());

        mockMvc.perform(post("/mic3/candidature/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    @Test
    void createApplicationWithFutureDateReturns400() throws Exception {
        CandidatureRequest request = new CandidatureRequest(1L, 10L, "Motivation", LocalDate.now().plusDays(1));

        mockMvc.perform(post("/mic3/candidature/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void remoteServiceUnavailableReturns503() throws Exception {
        Request req = dummyRequest("http://CANDIDAT/candidates/1");
        when(candidatClient.findById(1L))
                .thenThrow(new RetryableException(503, "Service unreachable", Request.HttpMethod.GET, (Long) null, req));

        CandidatureRequest request = new CandidatureRequest(1L, 10L, "Motivation", LocalDate.now());

        mockMvc.perform(post("/mic3/candidature/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void remoteDecodeErrorReturns502() throws Exception {
        Request req = dummyRequest("http://CANDIDAT/candidates/1");
        when(candidatClient.findById(1L))
                .thenThrow(new DecodeException(200, "Invalid JSON", req));

        mockMvc.perform(get("/mic3/candidature/candidat/1"))
                .andExpect(status().isBadGateway());
    }

    @Test
    void getUpdateAndDeleteApplicationFlow() throws Exception {
        when(candidatClient.findById(1L)).thenReturn(sampleCandidate);
        when(jobClient.findById(10L)).thenReturn(availableJob);

        CandidatureRequest createReq = new CandidatureRequest(1L, 10L, "Initial motivation", LocalDate.now());
        String responseJson = mockMvc.perform(post("/mic3/candidature/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        CandidatureResponse created = objectMapper.readValue(responseJson, CandidatureResponse.class);

        mockMvc.perform(get("/mic3/candidature/applications")
                        .param("candidateId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/mic3/candidature/applications/" + created.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidate.email").value("badia@example.com"))
                .andExpect(jsonPath("$.job.name").value("Java Spring Boot Developer"));

        ApplicationUpdateRequest updateReq = new ApplicationUpdateRequest("Updated motivation", LocalDate.now().minusDays(1));
        mockMvc.perform(put("/mic3/candidature/applications/" + created.id())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.motivation").value("Updated motivation"));

        mockMvc.perform(delete("/mic3/candidature/applications/" + created.id()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/mic3/candidature/applications/" + created.id()))
                .andExpect(status().isNotFound());
    }
}
