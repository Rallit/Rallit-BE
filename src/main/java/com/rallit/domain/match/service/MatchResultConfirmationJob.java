package com.rallit.domain.match.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MatchResultConfirmationJob {

	private final MatchResultConfirmation confirmation;

	@Scheduled(cron = "0 * * * * *")
	public void run() {
		try {
			confirmation.findDueMatchIds().forEach(this::confirm);
		} catch (RuntimeException failure) {
			log.error("Match result confirmation lookup failed", failure);
		}
	}

	private void confirm(Long matchId) {
		try {
			confirmation.confirm(matchId);
		} catch (RuntimeException failure) {
			log.error("Match result confirmation failed: matchId={}", matchId, failure);
		}
	}
}
