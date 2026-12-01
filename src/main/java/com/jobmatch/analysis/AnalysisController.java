package com.jobmatch.analysis;

import com.jobmatch.analysis.AnalysisDtos.AnalysisResponse;
import com.jobmatch.analysis.AnalysisDtos.AnalysisSummary;
import com.jobmatch.analysis.AnalysisDtos.AnalyzeRequest;
import com.jobmatch.analysis.AnalysisDtos.LlmInfo;
import com.jobmatch.auth.TokenService;
import com.jobmatch.llm.LlmProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Analyses", description = "Score a CV against a job posting")
public class AnalysisController {

    private final AnalysisService service;
    private final LlmProvider llm;

    public AnalysisController(AnalysisService service, LlmProvider llm) {
        this.service = service;
        this.llm = llm;
    }

    @PostMapping("/analyses")
    @Operation(summary = "Analyse a job posting against a CV",
            description = "Extracts requirements, scores the fit 0-100, lists missing skills and suggests CV edits. "
                    + "Rate limited per user and globally (429, reason RATE_LIMITED).")
    public ResponseEntity<AnalysisResponse> analyze(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AnalyzeRequest req) {
        Analysis a = service.analyze(TokenService.userId(jwt), req.jobText(), req.cvText());
        return ResponseEntity.created(URI.create("/api/analyses/" + a.getId())).body(AnalysisResponse.of(a));
    }

    @GetMapping("/analyses")
    @Operation(summary = "List stored analyses, newest first")
    public List<AnalysisSummary> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(TokenService.userId(jwt)).stream().map(AnalysisSummary::of).toList();
    }

    @GetMapping("/analyses/{id}")
    public AnalysisResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return AnalysisResponse.of(service.get(TokenService.userId(jwt), id));
    }

    @DeleteMapping("/analyses/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        service.delete(TokenService.userId(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/llm")
    @Operation(summary = "Which LLM provider and model the server uses")
    public LlmInfo llm() {
        return new LlmInfo(llm.name(), llm.model());
    }
}
