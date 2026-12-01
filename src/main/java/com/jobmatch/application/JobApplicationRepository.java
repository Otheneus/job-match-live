package com.jobmatch.application;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {

    @EntityGraph(attributePaths = "analysis")
    List<JobApplication> findByUserIdOrderByUpdatedAtDescIdDesc(Long userId);

    @EntityGraph(attributePaths = "analysis")
    List<JobApplication> findByUserIdAndStatusOrderByUpdatedAtDescIdDesc(Long userId, ApplicationStatus status);

    Optional<JobApplication> findByIdAndUserId(Long id, Long userId);

    @Query("select a.status, count(a) from JobApplication a where a.userId = :userId group by a.status")
    List<Object[]> countByStatus(@Param("userId") Long userId);
}
