package com.rallit.domain.match.service;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.exception.MatchApplicationErrorStatus;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.exception.MatchProposalErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchApplicationRepository.MatchApplicationCount;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.code.BaseErrorCode;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MatchProposalEligibility {

	private final UserRepository users;
	private final MatchApplicationRepository applications;
	private final MatchProposalRepository proposals;

	User findRecipient(User proposer, Long recipientId) {
		if (!proposer.isOnboardingCompleted()) {
			throw new GeneralException(MatchErrorStatus.MATCH_PROPOSAL_ONBOARDING_REQUIRED);
		}
		if (recipientId.equals(proposer.getId())) {
			throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_TO_SELF);
		}
		return users.findById(recipientId).filter(User::isOnboardingCompleted)
				.orElseThrow(() -> new GeneralException(UserErrorStatus.USER_NOT_FOUND));
	}

	static Optional<BaseErrorCode> recipientBlockReason(User recipient) {
		return recipient.canReceiveProposals() ? Optional.empty()
				: Optional.of(MatchProposalErrorStatus.RECIPIENT_NOT_ACCEPTING_PROPOSALS);
	}

	Optional<BaseErrorCode> blockReason(Match match, User recipient, Optional<MatchProposal> lastProposal, Instant now) {
		return Optional.ofNullable(
				blockReasons(List.of(match), recipient, lastProposal.stream().toList(), now).get(match.getId()));
	}

	Map<Long, BaseErrorCode> blockReasons(Collection<Match> matches, User recipient, Instant now) {
		if (matches.isEmpty()) {
			return Map.of();
		}
		return blockReasons(matches, recipient,
				proposals.findUnexpiredByMatchIdsAndRecipientId(idsOf(matches), recipient.getId()), now);
	}

	private Map<Long, BaseErrorCode> blockReasons(Collection<Match> matches, User recipient,
			List<MatchProposal> lastProposals, Instant now) {
		List<Long> matchIds = idsOf(matches);
		Set<Long> appliedMatchIds = applications.findMatchIdsByApplicantIdAndStatuses(matchIds, recipient.getId(),
				MatchApplicationStatus.ACTIVE);
		Map<Long, Long> occupiedSeats = applications.countByMatchIdsAndApplicantGenderAndStatuses(matchIds,
						recipient.getGender(), MatchApplicationStatus.SEAT_OCCUPYING).stream()
				.collect(Collectors.toMap(MatchApplicationCount::getMatchId, MatchApplicationCount::getCount));
		Map<Long, MatchProposal> lastProposalByMatchId = lastProposals.stream()
				.collect(Collectors.toMap(proposal -> proposal.getMatch().getId(), Function.identity()));
		Map<Long, BaseErrorCode> reasons = new HashMap<>();
		for (Match match : matches) {
			Long matchId = match.getId();
			blockReason(match, recipient, appliedMatchIds.contains(matchId), occupiedSeats.getOrDefault(matchId, 0L),
					lastProposalByMatchId.get(matchId), now)
					.ifPresent(reason -> reasons.put(matchId, reason));
		}
		return reasons;
	}

	private static Optional<BaseErrorCode> blockReason(Match match, User recipient, boolean applied, long occupiedSeats,
			MatchProposal lastProposal, Instant now) {
		var recipientReason = recipientBlockReason(recipient);
		if (recipientReason.isPresent()) {
			return recipientReason;
		}
		var closedReason = MatchApplicationEligibility.closedReason(match, now);
		if (closedReason.isPresent()) {
			return closedReason;
		}
		if (!MatchApplicationEligibility.recruitsGender(match, recipient.getGender())) {
			return Optional.of(MatchApplicationErrorStatus.GENDER_NOT_RECRUITED);
		}
		if (applied) {
			return Optional.of(MatchProposalErrorStatus.RECIPIENT_ALREADY_APPLIED);
		}
		if (occupiedSeats >= MatchApplicationEligibility.recruitCount(match, recipient.getGender())) {
			return Optional.of(MatchApplicationErrorStatus.RECRUITMENT_FULL);
		}
		return lastProposal == null ? Optional.empty() : resendBlockReason(lastProposal, now);
	}

	private static Optional<BaseErrorCode> resendBlockReason(MatchProposal lastProposal, Instant now) {
		return switch (lastProposal.statusAt(now)) {
			case REJECTED -> Optional.of(MatchProposalErrorStatus.PROPOSAL_REJECTED);
			case PENDING -> Optional.of(MatchProposalErrorStatus.PROPOSAL_DUPLICATED);
			case ACCEPTED, EXPIRED -> Optional.empty();
		};
	}

	private static List<Long> idsOf(Collection<Match> matches) {
		return matches.stream().map(Match::getId).toList();
	}
}
