package com.example.demo;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Component
public class RedisRateLimitingFilter extends OncePerRequestFilter {

    private static final int LIMIT_PER_SECOND = 5;

    private final StringRedisTemplate redisTemplate;

    public RedisRateLimitingFilter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // Only apply rate limiting to /hello endpoint (you can widen this to more paths)
        String path = request.getRequestURI();
        if ("/hello".equals(path)) {
            String clientId = getClientIdentifier(request);
            long currentSecond = Instant.now().getEpochSecond();
            String key = "rate_limit:" + clientId + ":" + currentSecond;

            Long currentCount = redisTemplate.opsForValue().increment(key);
            if (currentCount != null && currentCount == 1L) {
                // Set TTL of 1 second when key is first created
                redisTemplate.expire(key, 1, TimeUnit.SECONDS);
            }

            if (currentCount != null && currentCount > LIMIT_PER_SECOND) {
                response.setStatus(429); // Too Many Requests
                response.getWriter().write("Rate limit exceeded. Max " + LIMIT_PER_SECOND + " requests per second.");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private String getClientIdentifier(HttpServletRequest request) {
        // Simple per-IP rate limiting; you can customize this (e.g., by user id or API key)
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}


