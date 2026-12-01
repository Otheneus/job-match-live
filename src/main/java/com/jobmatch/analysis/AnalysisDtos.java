package com.jobmatch.analysis;

import com.jobmatch.llm.MatchResult.CvSuggestion;
import com.jobmatch.llm.MatchResult.Requirement;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class AnalysisDtos {

    private AnalysisDtos() {}

    public record AnalyzeRequest(
            @NotBlank @Size(min = 30, max = 20000, message = "paste the full job posting (30-20000 characters)")
            String jobText,
            @NotBlank @Size(min = 30, max = 20000, message = "paste the full CV text (30-20000 characters)")
            String cvText) {}

    public record AnalysisResponse(
            Long id,
            String jobTitle,
            String company,
            int score,
            int coverage,
            int llmScore,
            List<Requirement> requirements,
            List<String> missingSkills,
            List<CvSuggestion> suggestions,
            String summary,
            String provider,
            String model,
            Instant createdAt,
            String jobText,
            String cvText) {

        static AnalysisResponse of(Analysis a) {
            var r = a.getResult();
            return new AnalysisResponse(a.getId(), a.getJobTitle(), a.getCompany(), a.getScore(), a.getCoverage(),
                    a.getLlmScore(), r.requirements(), r.missingSkills(), r.suggestions(), r.summary(),
                    a.getProvider(), a.getModel(), a.getCreatedAt(), a.getJobText(), a.getCvText());
        }
    }

    public record AnalysisSummary(Long id, String jobTitle, String company, int score, String provider,
                                  Instant createdAt) {
        static AnalysisSummary of(Analysis a) {
            return new AnalysisSummary(a.getId(), a.getJobTitle(), a.getCompany(), a.getScore(),
                    a.getProvider(), a.getCreatedAt());
        }
    }

    public record LlmInfo(String provider, String model) {}
}
