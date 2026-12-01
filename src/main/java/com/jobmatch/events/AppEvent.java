package com.jobmatch.events;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "app_event")
public class AppEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private EventType type;

    private Long userId;
    private String detail;
    private Instant createdAt;

    protected AppEvent() {}

    public AppEvent(EventType type, Long userId, String detail, Instant createdAt) {
        this.type = type;
        this.userId = userId;
        this.detail = detail == null ? null : detail.length() <= 200 ? detail : detail.substring(0, 200);
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public EventType getType() { return type; }
    public Long getUserId() { return userId; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
}
