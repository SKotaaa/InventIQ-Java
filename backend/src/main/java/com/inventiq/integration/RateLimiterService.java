package com.inventiq.integration;

import com.inventiq.exception.RateLimitExceededException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class RateLimiterService {

    private final int maxRequestsPerMinute;
    private final Map<String, Deque<Instant>> requestTimestamps = new ConcurrentHashMap<>();

    public RateLimiterService(@Value("${app.gemini.rate-limit-per-minute:20}") int maxRequestsPerMinute) {
        this.maxRequestsPerMinute = Math.max(1, maxRequestsPerMinute);
    }

    public void checkLimit(String userId) {
        Deque<Instant> timestamps = requestTimestamps.computeIfAbsent(userId, k -> new ArrayDeque<>());
        Instant cutoff = Instant.now().minusSeconds(60);
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequestsPerMinute) {
                throw new RateLimitExceededException("AI rate limit exceeded. Please wait a minute before retrying.");
            }
            timestamps.addLast(Instant.now());
        }
    }
}
