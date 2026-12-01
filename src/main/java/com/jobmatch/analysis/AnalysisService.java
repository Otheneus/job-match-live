package com.jobmatch.analysis;

import com.jobmatch.common.ApiException;
import com.jobmatch.events.EventService;
import com.jobmatch.events.EventType;
import com.jobmatch.llm.LlmException;
import com.jobmatch.llm.LlmProvider;
import com.jobmatch.llm.MatchResult;
import com.jobmatch.llm.ScoreCalculator;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalysisService {

    private final AnalysisRepository repo;
    private final LlmProvider llm;
    private final AnalysisLimits limits;
    private final EventService events;

    public AnalysisService(AnalysisRepository repo, LlmProvider llm, AnalysisLimits limits, EventService events) {
        this.repo = repo;
        this.llm = llm;
        this.limits = limits;
        this.events = events;
    }

    /**
     * Checks the rate limits, records the request (so it counts even if the call fails), then
     * calls the LLM outside any transaction; only the insert is transactional (repo.save).
     */
    public Analysis analyze(long userId, String jobText, String cvText) {
        limits.check(userId);
        events.record(EventType.ANALYSIS_REQUESTED, userId, llm.name());
        MatchResult result;
        try {
            result = llm.analyze(jobText, cvText);
        } catch (LlmException e) {
            events.record(EventType.ANALYSIS_FAILED, userId, e.getMessage());
            throw e;
        }
        int coverage = ScoreCalculator.coverage(result);
        int score = ScoreCalculator.finalScore(result);
        return repo.save(new Analysis(userId, jobText.strip(), cvText.strip(), result, score, coverage,
                llm.name(), llm.model(), Instant.now(Clock.systemUTC())));
    }

    @Transactional(readOnly = true)
    public List<Analysis> list(long userId) {
        return repo.findByUserIdOrderByCreatedAtDescIdDesc(userId);
    }

    @Transactional(readOnly = true)
    public Analysis get(long userId, long id) {
        return repo.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Analysis " + id));
    }

    @Transactional
    public void delete(long userId, long id) {
        repo.delete(get(userId, id));
    }
}
