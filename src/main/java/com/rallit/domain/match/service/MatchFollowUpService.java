package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.rallit.domain.match.dto.response.MatchConfirmResponse;
import com.rallit.domain.match.dto.response.MatchRecruitmentExtendResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationExpireReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.user.enums.Gender;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchFollowUpService {

	private final MatchRepository matchRepository;
	private final MatchApplicationRepository matchApplicationRepository;
	private final MatchProposalRepository matchProposalRepository;
	private final Clock clock;
	private final ApplicationEventPublisher events;

	@Transactional
	public MatchRecruitmentExtendResponse extendRecruitment(Long userId, Long matchId) {
		Match match = lockHostedMatch(userId, matchId);
		match.extendRecruitment(occupiedCount(matchId, Gender.MALE), occupiedCount(matchId, Gender.FEMALE), now());
		return MatchRecruitmentExtendResponse.from(match);
	}

	@Transactional
	public MatchConfirmResponse confirmWithCurrentPlayers(Long userId, Long matchId) {
		Match match = lockHostedMatch(userId, matchId);
		List<MatchApplication> activeApplications = matchApplicationRepository.findAllByMatchIdAndStatusInForUpdate(
				matchId, MatchApplicationStatus.ACTIVE);
		Instant now = now();
		match.confirmWithCurrentPlayers(occupiedCount(activeApplications, Gender.MALE),
				occupiedCount(activeApplications, Gender.FEMALE), now);
		activeApplications.stream()
				.filter(application -> MatchApplicationStatus.SEAT_WAITING.contains(application.getStatus()))
				.forEach(application -> {
					application.expire(MatchApplicationExpireReason.CONFIRMED_WITH_CURRENT_PLAYERS, now);
					events.publishEvent(new MatchEvent.ApplicationExpired(application.getId(),
							MatchApplicationExpireReason.CONFIRMED_WITH_CURRENT_PLAYERS));
				});
		matchProposalRepository.findAllByMatchIdAndStatusForUpdate(matchId, MatchProposalStatus.PENDING)
				.forEach(proposal -> proposal.expire(now));
		events.publishEvent(new MatchEvent.MatchConfirmed(matchId));
		return MatchConfirmResponse.from(match);
	}

	private Match lockHostedMatch(Long userId, Long matchId) {
		Long hostId = matchRepository.findHostIdById(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		if (!hostId.equals(userId)) {
			throw new GeneralException(MatchErrorStatus.MATCH_FOLLOW_UP_NOT_HOST);
		}
		return matchRepository.findByIdForUpdate(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
	}

	private int occupiedCount(Long matchId, Gender gender) {
		return (int) matchApplicationRepository.countByMatchIdAndApplicantGenderAndStatusIn(matchId, gender,
				MatchApplicationStatus.SEAT_OCCUPYING);
	}

	private int occupiedCount(List<MatchApplication> applications, Gender gender) {
		return (int) applications.stream()
				.filter(application -> application.getApplicantGender() == gender
						&& MatchApplicationStatus.SEAT_OCCUPYING.contains(application.getStatus()))
				.count();
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
