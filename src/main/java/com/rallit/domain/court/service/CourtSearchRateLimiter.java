package com.rallit.domain.court.service;

import com.rallit.domain.court.exception.CourtErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.ratelimit.RedisRateLimiter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Slf4j
@Component
class CourtSearchRateLimiter {

	private final RedisRateLimiter limiter;
	private final int requestsPerMinute;

	CourtSearchRateLimiter(RedisRateLimiter limiter,
			@Value("${rallit.court.search.requests-per-minute}") int requestsPerMinute) {
		Assert.isTrue(requestsPerMinute > 0, "rallit.court.search.requests-per-minute must be positive");
		this.limiter = limiter;
		this.requestsPerMinute = requestsPerMinute;
	}

	void acquire(Long userId) {
		boolean acquired;
		try {
			acquired = limiter.tryAcquire("court:search", userId, requestsPerMinute);
		} catch (DataAccessException failure) {
			log.warn("Rate limit for court:search is unavailable", failure);
			return;
		}
		if (!acquired) {
			throw new GeneralException(CourtErrorStatus.COURT_SEARCH_RATE_LIMITED);
		}
	}
}
