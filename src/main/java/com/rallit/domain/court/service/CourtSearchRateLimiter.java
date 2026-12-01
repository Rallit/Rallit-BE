package com.rallit.domain.court.service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import com.rallit.domain.court.exception.CourtErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Slf4j
@Component
class CourtSearchRateLimiter {

	private static final Duration WINDOW = Duration.ofMinutes(1);
	private static final RedisScript<Long> INCREMENT = RedisScript.of("""
			local count = redis.call('incr', KEYS[1])
			if count == 1 then redis.call('pexpire', KEYS[1], ARGV[1]) end
			return count
			""", Long.class);

	private final StringRedisTemplate redis;
	private final Clock clock;
	private final int requestsPerMinute;

	CourtSearchRateLimiter(StringRedisTemplate redis, Clock clock,
			@Value("${rallit.court.search.requests-per-minute}") int requestsPerMinute) {
		Assert.isTrue(requestsPerMinute > 0, "rallit.court.search.requests-per-minute must be positive");
		this.redis = redis;
		this.clock = clock;
		this.requestsPerMinute = requestsPerMinute;
	}

	void acquire(Long userId) {
		String key = "court:search:" + userId + ":" + clock.millis() / WINDOW.toMillis();
		Long count;
		try {
			count = redis.execute(INCREMENT, List.of(key), String.valueOf(WINDOW.toMillis()));
		} catch (DataAccessException failure) {
			log.warn("Court search rate limit is unavailable", failure);
			return;
		}
		if (count != null && count > requestsPerMinute) {
			throw new GeneralException(CourtErrorStatus.COURT_SEARCH_RATE_LIMITED);
		}
	}
}
