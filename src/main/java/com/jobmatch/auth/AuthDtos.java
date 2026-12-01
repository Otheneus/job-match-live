package com.jobmatch.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;

public final class AuthDtos {
    private AuthDtos() {}

    public record SignupRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72, message = "password must be 8-72 characters") String password) {
        public SignupRequest { email = normalize(email); }
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
        public LoginRequest { email = normalize(email); }
    }

    /** E-mails are stored trimmed and lower-case, so log-in is case-insensitive. */
    static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    public record AuthResponse(String token, MeResponse user) {}

    /** What the UI needs about the signed-in user, including today's analysis quota. */
    public record MeResponse(long id, String email, boolean admin, int analysesLeftToday, int dailyLimit) {}
}
