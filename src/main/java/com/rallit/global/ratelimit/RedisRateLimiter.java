package com.rallit.global.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RedisRateLimiter {

	private static final Duration WINDOW = Duration.ofMinutes(1);
	private static final RedisScript<Long> INCREMENT = RedisScript.of("""
			local count = redis.call('incr', KEYS[1])
			if count == 1 then redis.call('pexpire', KEYS[1], ARGV[1]) end
			return count
			""", Long.class);

	private final StringRedisTemplate redis;
	private final Clock clock;

	public boolean tryAcquire(String name, Long userId, int requestsPerMinute) {
		String key = name + ":" + userId + ":" + clock.millis() / WINDOW.toMillis();
		Long count;
		try {
			count = redis.execute(INCREMENT, List.of(key), String.valueOf(WINDOW.toMillis()));
		} catch (DataAccessException failure) {
			log.warn("Rate limit for {} is unavailable", name, failure);
			return true;
		}
		return count == null || count <= requestsPerMinute;
	}
}
