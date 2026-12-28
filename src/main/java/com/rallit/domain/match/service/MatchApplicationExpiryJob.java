package com.rallit.domain.match.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MatchApplicationExpiryJob {

	private final MatchApplicationExpiry expiry;

	@Scheduled(cron = "0 * * * * *")
	public void run() {
		try {
			expiry.findOverdueMatchIds().forEach(this::expire);
		} catch (RuntimeException failure) {
			log.error("Application expiry lookup failed", failure);
		}
	}

	private void expire(Long matchId) {
		try {
			expiry.expire(matchId);
		} catch (RuntimeException failure) {
			log.error("Application expiry failed: matchId={}", matchId, failure);
		}
	}
}
