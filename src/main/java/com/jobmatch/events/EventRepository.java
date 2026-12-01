package com.jobmatch.events;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<AppEvent, Long> {

    long countByTypeAndCreatedAtAfter(EventType type, Instant since);

    long countByTypeAndUserIdAndCreatedAtAfter(EventType type, Long userId, Instant since);

    boolean existsByTypeAndUserIdAndCreatedAtAfter(EventType type, Long userId, Instant since);

    @Query("select count(distinct e.userId) from AppEvent e where e.userId is not null and e.createdAt > :since")
    long countActiveUsersSince(@Param("since") Instant since);

    /** Rows of [day (yyyy-mm-dd, UTC), type, events, distinct users] since the given time. */
    @Query(value = """
            select to_char(created_at at time zone 'UTC', 'YYYY-MM-DD') as day, type,
                   count(*) as n, count(distinct user_id) as users
            from app_event where created_at > :since
            group by 1, 2 order by 1
            """, nativeQuery = true)
    List<Object[]> dailyCounts(@Param("since") Instant since);

    /** Rows of [day, distinct users with any event]. */
    @Query(value = """
            select to_char(created_at at time zone 'UTC', 'YYYY-MM-DD') as day, count(distinct user_id)
            from app_event where created_at > :since and user_id is not null
            group by 1 order by 1
            """, nativeQuery = true)
    List<Object[]> dailyActiveUsers(@Param("since") Instant since);

    List<AppEvent> findTop20ByTypeInOrderByCreatedAtDesc(List<EventType> types);
}
