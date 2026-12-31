package com.rallit.domain.match.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MatchFinalDeadlineFollowUpJob {

	private final MatchFinalDeadlineFollowUp followUp;

	@Scheduled(cron = "0 * * * * *")
	public void run() {
		try {
			followUp.findDueMatchIds().forEach(this::process);
		} catch (RuntimeException failure) {
			log.error("Final deadline follow-up lookup failed", failure);
		}
	}

	private void process(Long matchId) {
		try {
			followUp.process(matchId);
		} catch (RuntimeException failure) {
			log.error("Final deadline follow-up failed: matchId={}", matchId, failure);
		}
	}
}
