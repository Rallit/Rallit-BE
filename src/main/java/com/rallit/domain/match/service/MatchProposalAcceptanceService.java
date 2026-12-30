package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import com.rallit.domain.match.dto.response.MatchProposalAcceptResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.exception.MatchProposalErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchProposalAcceptanceService {

	private final MatchProposalRepository proposals;
	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final UserRepository users;
	private final MatchApplicationEligibility eligibility;
	private final Clock clock;
	private final ApplicationEventPublisher events;

	@Transactional
	public MatchProposalAcceptResponse accept(Long userId, Long proposalId) {
		User recipient = users.findByIdForUpdate(userId)
				.orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
		Match match = proposals.findMatchIdByIdAndRecipientId(proposalId, userId).flatMap(matches::findByIdForUpdate)
				.orElseThrow(() -> new GeneralException(MatchProposalErrorStatus.PROPOSAL_NOT_FOUND));
		MatchProposal proposal = proposals.findByIdAndRecipientIdForUpdate(proposalId, userId)
				.orElseThrow(() -> new GeneralException(MatchProposalErrorStatus.PROPOSAL_NOT_FOUND));
		List<MatchApplication> previous = applications.findAllByMatchIdAndApplicantIdAndStatusInForUpdate(
				match.getId(), userId, MatchApplicationStatus.REAPPLY_BLOCKING);
		Instant now = now();
		validateUnanswered(proposal);
		validateRecruiting(match);
		proposal.accept(now);
		eligibility.blockReason(match, recipient, now, blockingStatuses(previous, proposal)).ifPresent(reason -> {
			throw new GeneralException(reason);
		});
		MatchApplication application = findPending(previous)
				.orElseGet(() -> MatchApplication.createFrom(proposal));
		application.acceptByProposal(now, MatchApplicationEligibility.paymentDueAt(match, now));
		applications.save(application);
		cancelOverlappingApplications(match, userId, now);
		events.publishEvent(new MatchEvent.ProposalAccepted(proposalId));
		return MatchProposalAcceptResponse.of(proposal, application);
	}

	private static void validateUnanswered(MatchProposal proposal) {
		if (proposal.isAnswered()) {
			throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_NOT_PENDING);
		}
	}

	private static void validateRecruiting(Match match) {
		if (match.getStatus() == MatchStatus.CANCELED) {
			throw new GeneralException(MatchErrorStatus.MATCH_CANCELED);
		}
		if (match.getStatus() != MatchStatus.RECRUITING) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_RECRUITING);
		}
	}

	private static List<MatchApplicationStatus> blockingStatuses(List<MatchApplication> previous,
			MatchProposal proposal) {
		return previous.stream()
				.filter(application -> application.blocksAccepting(proposal))
				.map(MatchApplication::getStatus)
				.toList();
	}

	private static Optional<MatchApplication> findPending(List<MatchApplication> previous) {
		return previous.stream()
				.filter(application -> application.getStatus() == MatchApplicationStatus.PENDING)
				.findFirst();
	}

	private void cancelOverlappingApplications(Match match, Long applicantId, Instant now) {
		applications.findPendingOverlappingForUpdate(applicantId, match.getId(), match.getCourtSlot().getStartsAt(),
						match.getCourtSlot().getEndsAt(), now)
				.forEach(application -> application.cancel(MatchApplicationCancelReason.SCHEDULE_CONFLICT, now));
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
