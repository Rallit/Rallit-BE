package com.rallit.domain.match.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.exception.MatchApplicationErrorStatus;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.exception.MatchProposalErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.global.apiPayload.code.BaseErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MatchApplicationEligibility {

	private static final Duration FINAL_DEADLINE_BEFORE_START = Duration.ofHours(1);

	private final MatchApplicationRepository applications;
	private final MatchProposalRepository proposals;

	Optional<BaseErrorCode> blockReason(Match match, User applicant, Instant now) {
		boolean host = match.getHost().getId().equals(applicant.getId());
		if (match.isHidden() && !host
				&& !proposals.existsByMatchIdAndRecipientId(match.getId(), applicant.getId())) {
			return Optional.of(MatchErrorStatus.MATCH_NOT_FOUND);
		}
		var closedReason = closedReason(match, now);
		if (closedReason.isPresent()) {
			return closedReason;
		}
		if (host) {
			return Optional.of(MatchApplicationErrorStatus.HOST_NOT_ALLOWED);
		}
		if (!recruitsGender(match, applicant.getGender())) {
			return Optional.of(MatchApplicationErrorStatus.GENDER_NOT_RECRUITED);
		}
		var statuses = applications.findStatusesByMatchIdAndApplicantIdAndStatusIn(match.getId(), applicant.getId(),
				MatchApplicationStatus.REAPPLY_BLOCKING);
		if (statuses.stream().anyMatch(MatchApplicationStatus.ACTIVE::contains)) {
			return Optional.of(MatchApplicationErrorStatus.APPLICATION_DUPLICATED);
		}
		if (statuses.contains(MatchApplicationStatus.REJECTED)) {
			return Optional.of(MatchApplicationErrorStatus.APPLICATION_REJECTED);
		}
		if (isFull(match, applicant.getGender())) {
			return Optional.of(MatchApplicationErrorStatus.RECRUITMENT_FULL);
		}
		if (match.isHidden()) {
			return Optional.of(MatchApplicationErrorStatus.PROPOSAL_ONLY);
		}
		return Optional.empty();
	}

	Optional<BaseErrorCode> proposalBlockReason(Match match, User recipient, Instant now) {
		var closedReason = closedReason(match, now);
		if (closedReason.isPresent()) {
			return closedReason;
		}
		if (!recruitsGender(match, recipient.getGender())) {
			return Optional.of(MatchApplicationErrorStatus.GENDER_NOT_RECRUITED);
		}
		if (!applications.findStatusesByMatchIdAndApplicantIdAndStatusIn(match.getId(), recipient.getId(),
				MatchApplicationStatus.ACTIVE).isEmpty()) {
			return Optional.of(MatchProposalErrorStatus.RECIPIENT_ALREADY_APPLIED);
		}
		if (isFull(match, recipient.getGender())) {
			return Optional.of(MatchApplicationErrorStatus.RECRUITMENT_FULL);
		}
		return Optional.empty();
	}

	static Optional<BaseErrorCode> closedReason(Match match, Instant now) {
		if (match.getStatus() != MatchStatus.RECRUITING) {
			return Optional.of(MatchErrorStatus.MATCH_NOT_RECRUITING);
		}
		if (!isWithinRecruitmentWindow(match, now)) {
			return Optional.of(MatchErrorStatus.MATCH_RECRUITMENT_CLOSED);
		}
		return Optional.empty();
	}

	static Instant finalDeadline(Match match) {
		return finalDeadline(match.getCourtSlot().getStartsAt());
	}

	static Instant finalDeadline(Instant startsAt) {
		return startsAt.minus(FINAL_DEADLINE_BEFORE_START);
	}

	static boolean isWithinRecruitmentWindow(Match match, Instant now) {
		return now.isBefore(match.getRecruitmentDeadline()) && now.isBefore(finalDeadline(match));
	}

	private boolean isFull(Match match, Gender gender) {
		return applications.countByMatchIdAndApplicantGenderAndStatusIn(match.getId(), gender,
				MatchApplicationStatus.SEAT_OCCUPYING) >= recruitCount(match, gender);
	}

	private static boolean recruitsGender(Match match, Gender gender) {
		return recruitCount(match, gender) > 0
				&& (!match.isSameGenderOnly() || match.getHost().getGender() == gender);
	}

	private static int recruitCount(Match match, Gender gender) {
		return gender == Gender.MALE ? match.getMaleRecruitCount() : match.getFemaleRecruitCount();
	}
}
