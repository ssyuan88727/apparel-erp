package com.apparel.erp.auth.service;

import com.apparel.erp.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory per-IP login brute-force protection.
 * Locks an IP for 5 minutes after consecutive failed login attempts.
 */
@Component
public class LoginRateLimiter {

    private final int maxAttempts;
    private final long lockoutMinutes;
    private final ConcurrentHashMap<String, AttemptState> attempts = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${erp.security.login-rate-limit.max-attempts:5}") int maxAttempts,
            @Value("${erp.security.login-rate-limit.lockout-minutes:5}") long lockoutMinutes) {
        this.maxAttempts = maxAttempts;
        this.lockoutMinutes = lockoutMinutes;
    }

    public void checkAllowed(String clientIp) {
        AttemptState state = attempts.get(clientIp);
        if (state == null || state.lockedUntil() == null) {
            return;
        }
        Instant now = Instant.now();
        if (now.isBefore(state.lockedUntil())) {
            throw new BusinessException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "TOO_MANY_LOGIN_ATTEMPTS",
                    "連續登入失敗次數過多，請於 5 分鐘後再試。"
            );
        }
        attempts.remove(clientIp, state);
    }

    public void recordFailure(String clientIp) {
        Instant now = Instant.now();
        attempts.compute(clientIp, (ip, existing) -> {
            if (existing == null || (existing.lockedUntil() != null && !now.isBefore(existing.lockedUntil()))) {
                int count = 1;
                Instant lockedUntil = count >= maxAttempts ? now.plus(lockoutMinutes, ChronoUnit.MINUTES) : null;
                return new AttemptState(count, lockedUntil);
            }
            int nextCount = existing.failures() + 1;
            Instant lockedUntil = nextCount >= maxAttempts ? now.plus(lockoutMinutes, ChronoUnit.MINUTES) : null;
            return new AttemptState(nextCount, lockedUntil);
        });
    }

    public void reset(String clientIp) {
        attempts.remove(clientIp);
    }

    private record AttemptState(int failures, Instant lockedUntil) {
    }
}
