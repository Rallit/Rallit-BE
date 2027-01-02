package com.rallit.domain.match.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MatchCompletionJob {

	private final MatchCompletion completion;

	@Scheduled(cron = "0 * * * * *")
	public void run() {
		try {
			completion.findDueMatchIds().forEach(this::complete);
		} catch (RuntimeException failure) {
			log.error("Match completion lookup failed", failure);
		}
	}

	private void complete(Long matchId) {
		try {
			completion.complete(matchId);
		} catch (RuntimeException failure) {
			log.error("Match completion failed: matchId={}", matchId, failure);
		}
	}
}
