package com.jobmatch.feedback;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {
    List<Feedback> findTop200ByOrderByCreatedAtDesc();

    long countByUserIdAndCreatedAtAfter(Long userId, Instant since);
}
