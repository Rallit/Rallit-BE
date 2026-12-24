package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.court.exception.CourtErrorStatus;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.dto.request.MatchCreateRequest;
import com.rallit.domain.match.dto.request.MatchCreateRequest.Recruitment;
import com.rallit.domain.match.dto.request.MatchCreateRequest.Reservation;
import com.rallit.domain.match.dto.response.MatchCreateResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchCreationService {

	private final UserRepository users;
	private final CourtRepository courts;
	private final CourtSlotRepository courtSlots;
	private final MatchRepository matches;
	private final MatchCancellationService cancellation;
	private final Clock clock;

	@Transactional
	public MatchCreateResponse create(Long userId, MatchCreateRequest request) {
		return MatchCreateResponse.from(open(userId, request.reservation(), request.recruitment(), false, false));
	}

	@Transactional
	public Match createForProposal(Long userId, Reservation reservation, Recruitment recruitment, boolean ranked) {
		return open(userId, reservation, recruitment, true, ranked);
	}

	private Match open(Long userId, Reservation reservation, Recruitment recruitment, boolean hidden, boolean ranked) {
		var host = users.findByIdForUpdate(userId).orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
		if (!host.isOnboardingCompleted()) {
			throw new GeneralException(MatchErrorStatus.MATCH_CREATE_ONBOARDING_REQUIRED);
		}
		var now = now();
		var schedule = MatchCreationRules.schedule(reservation, now);
		MatchCreationRules.validateRecruitment(recruitment, host.getGender());
		var court = courts.findById(reservation.courtId())
				.orElseThrow(() -> new GeneralException(CourtErrorStatus.COURT_NOT_FOUND));
		var courtNumber = reservation.courtNumber().strip();
		cancellation.cancelAbandonedHiddenMatches(userId, court.getId(), courtNumber, schedule.startsAt(),
				schedule.endsAt(), now);
		if (matches.existsOverlappingHostedMatch(userId, court.getId(), courtNumber, schedule.startsAt(),
				schedule.endsAt(), MatchStatus.CANCELED)) {
			throw new GeneralException(MatchErrorStatus.MATCH_DUPLICATED);
		}
		var slot = courtSlots.save(CourtSlot.builder()
				.court(court)
				.registrant(host)
				.courtNumber(courtNumber)
				.startsAt(schedule.startsAt())
				.endsAt(schedule.endsAt())
				.build());
		return matches.saveAndFlush(Match.builder()
				.courtSlot(slot)
				.host(host)
				.matchTypes(recruitment.matchTypes())
				.sameGenderOnly(recruitment.sameGenderOnly())
				.maleRecruitCount(recruitment.maleRecruitCount())
				.femaleRecruitCount(recruitment.femaleRecruitCount())
				.minNtrp(recruitment.minNtrp())
				.maxNtrp(recruitment.maxNtrp())
				.preferredAgeGroups(recruitment.preferredAgeGroups())
				.participationFee(recruitment.participationFee())
				.recruitmentDeadline(schedule.recruitmentDeadline())
				.hidden(hidden)
				.ranked(ranked)
				.build());
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
