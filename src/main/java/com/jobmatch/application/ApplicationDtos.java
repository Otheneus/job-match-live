package com.jobmatch.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ApplicationDtos {

    private ApplicationDtos() {}

    /** Used for create (status optional, default APPLIED) and for full update (status ignored). */
    public record ApplicationRequest(
            @NotBlank @Size(max = 200) String company,
            @NotBlank @Size(max = 200) String role,
            @Size(max = 1000) @Pattern(regexp = "^$|^https?://\\S+$", message = "must be an http(s) URL")
            String link,
            @Size(max = 10000) String notes,
            Long analysisId,
            ApplicationStatus status) {}

    public record StatusRequest(
            @NotNull ApplicationStatus status,
            @Size(max = 500) String note) {}

    public record StatusChangeView(ApplicationStatus from, ApplicationStatus to, String note, Instant changedAt) {
        static StatusChangeView of(StatusChange c) {
            return new StatusChangeView(c.getFromStatus(), c.getToStatus(), c.getNote(), c.getChangedAt());
        }
    }

    public record ApplicationView(
            Long id,
            String company,
            String role,
            String link,
            String notes,
            ApplicationStatus status,
            Long analysisId,
            Integer analysisScore,
            Instant createdAt,
            Instant updatedAt,
            Instant statusChangedAt,
            List<StatusChangeView> history) {

        static ApplicationView of(JobApplication a, boolean withHistory) {
            var an = a.getAnalysis();
            return new ApplicationView(a.getId(), a.getCompany(), a.getRole(), a.getLink(), a.getNotes(),
                    a.getStatus(), an == null ? null : an.getId(), an == null ? null : an.getScore(),
                    a.getCreatedAt(), a.getUpdatedAt(), a.getStatusChangedAt(),
                    withHistory ? a.getHistory().stream().map(StatusChangeView::of).toList() : null);
        }
    }

    public record Stats(long total, Map<ApplicationStatus, Long> byStatus) {}
}
