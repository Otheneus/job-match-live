package com.jobmatch.application;

import com.jobmatch.analysis.Analysis;
import com.jobmatch.analysis.AnalysisRepository;
import com.jobmatch.application.ApplicationDtos.ApplicationRequest;
import com.jobmatch.application.ApplicationDtos.ApplicationView;
import com.jobmatch.application.ApplicationDtos.Stats;
import com.jobmatch.common.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicationService {

    private final JobApplicationRepository repo;
    private final AnalysisRepository analyses;
    private final Clock clock;

    public ApplicationService(JobApplicationRepository repo, AnalysisRepository analyses) {
        this.repo = repo;
        this.analyses = analyses;
        this.clock = Clock.systemUTC();
    }

    @Transactional
    public ApplicationView create(long userId, ApplicationRequest req) {
        ApplicationStatus status = req.status() == null ? ApplicationStatus.APPLIED : req.status();
        JobApplication a = new JobApplication(userId, req.company().strip(), req.role().strip(), blankToNull(req.link()),
                blankToNull(req.notes()), analysis(userId, req.analysisId()), status, Instant.now(clock));
        return ApplicationView.of(repo.save(a), true);
    }

    @Transactional(readOnly = true)
    public List<ApplicationView> list(long userId, ApplicationStatus status) {
        List<JobApplication> rows = status == null
                ? repo.findByUserIdOrderByUpdatedAtDescIdDesc(userId)
                : repo.findByUserIdAndStatusOrderByUpdatedAtDescIdDesc(userId, status);
        return rows.stream().map(a -> ApplicationView.of(a, false)).toList();
    }

    @Transactional(readOnly = true)
    public ApplicationView get(long userId, long id) {
        return ApplicationView.of(find(userId, id), true);
    }

    @Transactional
    public ApplicationView update(long userId, long id, ApplicationRequest req) {
        JobApplication a = find(userId, id);
        a.update(req.company().strip(), req.role().strip(), blankToNull(req.link()), blankToNull(req.notes()),
                analysis(userId, req.analysisId()), Instant.now(clock));
        return ApplicationView.of(a, true);
    }

    @Transactional
    public ApplicationView changeStatus(long userId, long id, ApplicationStatus status, String note) {
        JobApplication a = find(userId, id);
        if (!a.moveTo(status, blankToNull(note), Instant.now(clock))) {
            throw new ApiException(HttpStatus.CONFLICT, "STATUS_UNCHANGED", "Application is already " + status);
        }
        repo.flush();
        return ApplicationView.of(a, true);
    }

    @Transactional
    public void delete(long userId, long id) {
        repo.delete(find(userId, id));
    }

    @Transactional(readOnly = true)
    public Stats stats(long userId) {
        Map<ApplicationStatus, Long> by = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus s : ApplicationStatus.values()) by.put(s, 0L);
        long total = 0;
        for (Object[] row : repo.countByStatus(userId)) {
            long n = (Long) row[1];
            by.put((ApplicationStatus) row[0], n);
            total += n;
        }
        return new Stats(total, by);
    }

    private JobApplication find(long userId, long id) {
        return repo.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Application " + id));
    }

    /** Only the user's own analyses can be linked; anyone else's id looks like a missing one. */
    private Analysis analysis(long userId, Long id) {
        if (id == null) return null;
        return analyses.findByIdAndUserId(id, userId).orElseThrow(() ->
                new ApiException(HttpStatus.BAD_REQUEST, "UNKNOWN_ANALYSIS", "Analysis " + id + " does not exist"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
