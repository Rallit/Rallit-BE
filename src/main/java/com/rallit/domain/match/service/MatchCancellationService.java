package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.response.MatchCancelResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchCancellationService {

	private final MatchRepository matchRepository;
	private final MatchApplicationRepository matchApplicationRepository;
	private final MatchProposalRepository matchProposalRepository;
	private final Clock clock;

	@Transactional
	public MatchCancelResponse cancelByHost(Long userId, Long matchId, MatchCancelRequest request) {
		Long hostId = matchRepository.findVisibleHostId(matchId, userId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		if (!hostId.equals(userId)) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_HOST);
		}
		Match match = matchRepository.findByIdForUpdate(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
		cancel(match, request.reason(), request.detail(), now);
		return MatchCancelResponse.from(match);
	}

	@Transactional
	public void cancelAbandonedHiddenMatches(Long hostId, Long courtId, String courtNumber, Instant startsAt,
			Instant endsAt, Instant now) {
		matchRepository.findOverlappingHiddenMatchesForUpdate(hostId, courtId, courtNumber, startsAt, endsAt,
						MatchStatus.RECRUITING, now)
				.stream()
				.filter(match -> isAbandoned(match, now))
				.forEach(match -> cancel(match, MatchCancelReason.NOT_ENOUGH_PLAYERS, null, now));
	}

	private boolean isAbandoned(Match match, Instant now) {
		return !matchApplicationRepository.existsByMatchIdAndStatusIn(match.getId(), MatchApplicationStatus.ACTIVE)
				&& !matchProposalRepository.existsByMatchIdAndStatusInAndReplyDueAtAfter(match.getId(),
						MatchProposalStatus.REPLY_CHANGEABLE, now);
	}

	private void cancel(Match match, MatchCancelReason reason, String detail, Instant now) {
		match.cancel(reason, detail, now);
		matchApplicationRepository.findAllByMatchIdAndStatusInForUpdate(match.getId(), MatchApplicationStatus.ACTIVE)
				.forEach(application -> application.cancel(MatchApplicationCancelReason.MATCH_CANCELED, now));
		matchProposalRepository.findAllByMatchIdAndStatusForUpdate(match.getId(), MatchProposalStatus.PENDING)
				.forEach(proposal -> proposal.expire(now));
	}
}
