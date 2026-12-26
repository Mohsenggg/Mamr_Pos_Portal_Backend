package com.mamr.management_portal_backend.auth.business.security;

import com.mamr.management_portal_backend.common.business.exception.TooManyRequestsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Slf4j
public class LoginRateLimiter {

    private static final int MAX_TRACKED_KEYS = 10_000;

    private final int maxAttempts;
    private final long windowSeconds;
    private final long lockoutSeconds;
    private final ConcurrentHashMap<String, AttemptWindow> buckets = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${app.auth.rate-limit.max-attempts:10}") int maxAttempts,
            @Value("${app.auth.rate-limit.window-seconds:300}") long windowSeconds,
            @Value("${app.auth.rate-limit.lockout-seconds:900}") long lockoutSeconds
    ) {
        this.maxAttempts = Math.max(maxAttempts, 1);
        this.windowSeconds = Math.max(windowSeconds, 1L);
        this.lockoutSeconds = Math.max(lockoutSeconds, 1L);
    }

    public void checkAllowed(String clientIp, String username) {
        Instant now = Instant.now();
        checkKey(ipKey(clientIp), now);
        checkKey(userKey(username), now);
    }

    public void recordFailure(String clientIp, String username) {
        Instant now = Instant.now();
        evictIfNeeded(now);
        incrementKey(ipKey(clientIp), now);
        incrementKey(userKey(username), now);
    }

    public void recordSuccess(String clientIp, String username) {
        String userKey = userKey(username);
        if (userKey != null) {
            buckets.remove(userKey);
        }
        String ipKey = ipKey(clientIp);
        if (ipKey != null) {
            buckets.remove(ipKey);
        }
    }

    public void clearAll() {
        buckets.clear();
    }

    private void checkKey(String key, Instant now) {
        if (key == null) {
            return;
        }
        AttemptWindow window = buckets.get(key);
        if (window == null) {
            return;
        }
        synchronized (window) {
            if (window.lockedUntil != null && now.isBefore(window.lockedUntil)) {
                log.warn("Rate-limited login attempt for key={}", key);
                throw new TooManyRequestsException("Too many failed login attempts. Please try again later.");
            }
            if (window.lockedUntil != null && !now.isBefore(window.lockedUntil)) {
                buckets.remove(key, window);
            }
        }
    }

    private void incrementKey(String key, Instant now) {
        if (key == null) {
            return;
        }
        AttemptWindow window = buckets.computeIfAbsent(key, k -> new AttemptWindow(now));
        synchronized (window) {
            if (window.lockedUntil != null && now.isBefore(window.lockedUntil)) {
                return;
            }
            if (window.windowStart.plusSeconds(windowSeconds).isBefore(now)) {
                window.windowStart = now;
                window.attempts = 0;
                window.lockedUntil = null;
            }
            window.attempts++;
            if (window.attempts >= maxAttempts) {
                window.lockedUntil = now.plusSeconds(lockoutSeconds);
                log.warn("Locked out login key={} for {}s after {} failed attempts", key, lockoutSeconds, window.attempts);
            }
        }
    }

    private void evictIfNeeded(Instant now) {
        if (buckets.size() < MAX_TRACKED_KEYS) {
            return;
        }
        Iterator<Map.Entry<String, AttemptWindow>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, AttemptWindow> entry = it.next();
            AttemptWindow w = entry.getValue();
            synchronized (w) {
                boolean expiredLock = w.lockedUntil != null && !now.isBefore(w.lockedUntil);
                boolean expiredWindow = w.lockedUntil == null && w.windowStart.plusSeconds(windowSeconds).isBefore(now);
                if (expiredLock || expiredWindow) {
                    it.remove();
                }
            }
        }
    }

    private String ipKey(String clientIp) {
        return (clientIp == null || clientIp.isBlank()) ? null : "ip:" + clientIp.trim();
    }

    private String userKey(String username) {
        return (username == null || username.isBlank()) ? null : "user:" + username.trim().toLowerCase();
    }

    private static final class AttemptWindow {
        private Instant windowStart;
        private int attempts;
        private Instant lockedUntil;

        private AttemptWindow(Instant windowStart) {
            this.windowStart = windowStart;
        }
    }
}
