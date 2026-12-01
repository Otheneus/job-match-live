package com.jobmatch.feedback;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

@Entity
public class Feedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private Integer rating;
    private String message;
    private String page;
    private Instant createdAt;

    protected Feedback() {}

    public Feedback(Long userId, Integer rating, String message, String page, Instant createdAt) {
        this.userId = userId;
        this.rating = rating;
        this.message = message;
        this.page = page;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Integer getRating() { return rating; }
    public String getMessage() { return message; }
    public String getPage() { return page; }
    public Instant getCreatedAt() { return createdAt; }
}
