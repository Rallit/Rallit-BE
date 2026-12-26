package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.response.MatchCancelResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchCancellationService {

	private final MatchRepository matchRepository;
	private final MatchApplicationRepository matchApplicationRepository;
	private final MatchProposalRepository matchProposalRepository;
	private final Clock clock;
	private final ApplicationEventPublisher events;

	@Transactional
	public MatchCancelResponse cancelByHost(Long userId, Long matchId, MatchCancelRequest request) {
		Long hostId = matchRepository.findHostIdById(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		if (!hostId.equals(userId)) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_HOST);
		}
		Match match = matchRepository.findByIdForUpdate(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
		match.cancel(request.reason(), request.detail(), now);
		matchApplicationRepository.findAllByMatchIdAndStatusInForUpdate(matchId, MatchApplicationStatus.ACTIVE)
				.forEach(application -> application.cancel(MatchApplicationCancelReason.MATCH_CANCELED, now));
		matchProposalRepository.findAllByMatchIdAndStatusForUpdate(matchId, MatchProposalStatus.PENDING)
				.forEach(proposal -> proposal.expire(now));
		events.publishEvent(new MatchEvent.MatchCanceled(matchId));
		return MatchCancelResponse.from(match);
	}
}
