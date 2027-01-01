package com.rallit.domain.match.service;

import java.time.Instant;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MatchVacancyHandler {

	private final MatchApplicationRepository applications;
	private final ApplicationEventPublisher events;

	void handle(Match match, Instant now) {
		if (match.getStatus() != MatchStatus.CONFIRMED) {
			return;
		}
		boolean empty = !applications.existsByMatchIdAndStatusIn(match.getId(), MatchApplicationStatus.SEAT_OCCUPYING);
		if (MatchApplicationEligibility.isWithinRecruitmentWindow(match, now)) {
			if (empty) {
				match.reopen();
			} else {
				match.reopenIfFilled();
			}
		} else if (empty) {
			match.cancelWithoutParticipants(now);
			events.publishEvent(new MatchEvent.MatchCanceledWithoutParticipants(match.getId()));
		}
	}
}
