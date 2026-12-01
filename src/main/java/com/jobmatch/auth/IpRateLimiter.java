package com.jobmatch.auth;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory sliding window per client IP, used for sign-ups and failed logins. Fine for one
 * small instance; a restart clears it, which only makes it more lenient. The LLM budget itself
 * is protected by the database-backed limits in AnalysisLimits, not by this class.
 */
public class IpRateLimiter {

    private final int max;
    private final Duration window;
    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();

    public IpRateLimiter(int max, Duration window) {
        this.max = max;
        this.window = window;
    }

    /** True if the key is already at the limit. Does not record a hit. */
    public boolean isLimited(String key) {
        if (max <= 0) return false;
        Deque<Instant> q = hits.get(key);
        if (q == null) return false;
        synchronized (q) {
            prune(q);
            return q.size() >= max;
        }
    }

    public void hit(String key) {
        if (max <= 0) return;
        Deque<Instant> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            prune(q);
            q.addLast(Instant.now());
        }
        if (hits.size() > 10_000) hits.values().removeIf(d -> { synchronized (d) { prune(d); return d.isEmpty(); } });
    }

    private void prune(Deque<Instant> q) {
        Instant cutoff = Instant.now().minus(window);
        while (!q.isEmpty() && q.peekFirst().isBefore(cutoff)) q.pollFirst();
    }

    /**
     * Client IP behind a proxy. Render runs behind Cloudflare, which sets CF-Connecting-IP;
     * otherwise use the last X-Forwarded-For hop, the one our own proxy added.
     */
    public static String clientIp(HttpServletRequest req) {
        String cf = req.getHeader("CF-Connecting-IP");
        if (cf != null && !cf.isBlank()) return cf.strip();
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String[] parts = xff.split(",");
            return parts[parts.length - 1].strip();
        }
        return req.getRemoteAddr();
    }
}
