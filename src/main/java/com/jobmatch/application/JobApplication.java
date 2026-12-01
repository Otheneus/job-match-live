package com.jobmatch.application;

import com.jobmatch.analysis.Analysis;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
public class JobApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private String company;
    private String role;
    private String link;
    private String notes;

    @Enumerated(EnumType.STRING)
    private ApplicationStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "analysis_id")
    private Analysis analysis;

    private Instant createdAt;
    private Instant updatedAt;
    private Instant statusChangedAt;

    @OneToMany(mappedBy = "application", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC, id ASC")
    private List<StatusChange> history = new ArrayList<>();

    protected JobApplication() {}

    public JobApplication(long userId, String company, String role, String link, String notes, Analysis analysis,
                          ApplicationStatus status, Instant now) {
        this.userId = userId;
        this.company = company;
        this.role = role;
        this.link = link;
        this.notes = notes;
        this.analysis = analysis;
        this.status = status;
        this.createdAt = now;
        this.updatedAt = now;
        this.statusChangedAt = now;
        history.add(new StatusChange(this, null, status, "Created", now));
    }

    public void update(String company, String role, String link, String notes, Analysis analysis, Instant now) {
        this.company = company;
        this.role = role;
        this.link = link;
        this.notes = notes;
        this.analysis = analysis;
        this.updatedAt = now;
    }

    /** Moves to a new status and records the move. Returns false if it is already in that status. */
    public boolean moveTo(ApplicationStatus next, String note, Instant now) {
        if (next == status) return false;
        history.add(new StatusChange(this, status, next, note, now));
        this.status = next;
        this.statusChangedAt = now;
        this.updatedAt = now;
        return true;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getCompany() { return company; }
    public String getRole() { return role; }
    public String getLink() { return link; }
    public String getNotes() { return notes; }
    public ApplicationStatus getStatus() { return status; }
    public Analysis getAnalysis() { return analysis; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getStatusChangedAt() { return statusChangedAt; }
    public List<StatusChange> getHistory() { return history; }
}
