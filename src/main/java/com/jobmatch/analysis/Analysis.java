package com.jobmatch.analysis;

import com.jobmatch.llm.MatchResult;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

/** One stored CV-vs-job analysis. The full validated model answer lives in result_json. */
@Entity
public class Analysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private String jobTitle;
    private String company;
    private String jobText;
    private String cvText;
    private int score;
    private int coverage;
    private int llmScore;

    @Column(name = "result_json")
    @Convert(converter = MatchResultJsonConverter.class)
    private MatchResult result;

    private String provider;
    private String model;
    private Instant createdAt;

    protected Analysis() {}

    public Analysis(long userId, String jobText, String cvText, MatchResult result, int score, int coverage,
                    String provider, String model, Instant createdAt) {
        this.userId = userId;
        this.jobTitle = cut(result.jobTitle(), 200);
        this.company = cut(result.company(), 200);
        this.jobText = jobText;
        this.cvText = cvText;
        this.result = result;
        this.score = score;
        this.coverage = coverage;
        this.llmScore = result.llmScore();
        this.provider = provider;
        this.model = cut(model, 80);
        this.createdAt = createdAt;
    }

    private static String cut(String s, int max) {
        return s == null ? "" : s.length() <= max ? s : s.substring(0, max);
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getJobTitle() { return jobTitle; }
    public String getCompany() { return company; }
    public String getJobText() { return jobText; }
    public String getCvText() { return cvText; }
    public int getScore() { return score; }
    public int getCoverage() { return coverage; }
    public int getLlmScore() { return llmScore; }
    public MatchResult getResult() { return result; }
    public String getProvider() { return provider; }
    public String getModel() { return model; }
    public Instant getCreatedAt() { return createdAt; }
}
