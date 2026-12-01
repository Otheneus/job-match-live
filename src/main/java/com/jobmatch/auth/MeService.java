package com.jobmatch.auth;

import com.jobmatch.analysis.AnalysisLimits;
import com.jobmatch.auth.AuthDtos.MeResponse;
import com.jobmatch.common.ApiException;
import com.jobmatch.user.AppUser;
import com.jobmatch.user.UserRepository;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MeService {

    private final UserRepository users;
    private final AnalysisLimits limits;
    private final Set<String> adminEmails;

    public MeService(UserRepository users, AnalysisLimits limits, @Value("${app.admin-emails:}") String adminEmails) {
        this.users = users;
        this.limits = limits;
        this.adminEmails = Arrays.stream(adminEmails.split(","))
                .map(s -> s.strip().toLowerCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    public MeResponse view(AppUser u) {
        return new MeResponse(u.getId(), u.getEmail(), isAdmin(u), limits.leftToday(u.getId()), limits.dailyLimit());
    }

    public boolean isAdmin(AppUser u) {
        return adminEmails.contains(u.getEmail());
    }

    /** Loads the user and stamps last_seen_at. A token for a deleted account gets 401. */
    @Transactional
    public AppUser touch(long userId) {
        AppUser u = find(userId);
        u.seen(Instant.now());
        return u;
    }

    @Transactional(readOnly = true)
    public AppUser find(long userId) {
        return users.findById(userId).orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, "NO_ACCOUNT", "This account no longer exists. Sign up again."));
    }

    /** Deletes the account; analyses and applications go with it (ON DELETE CASCADE). */
    @Transactional
    public void delete(long userId) {
        users.delete(find(userId));
    }
}
