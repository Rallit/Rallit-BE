package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.rallit.domain.match.dto.request.MatchProposalCreateRequest;
import com.rallit.domain.match.dto.request.MatchProposalCreateRequest.NewMatch;
import com.rallit.domain.match.dto.response.MatchProposalResponse;
import com.rallit.domain.match.dto.response.ReceivedProposalResponse;
import com.rallit.domain.match.dto.response.SentProposalResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.exception.MatchProposalErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.TimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchProposalService {

	private static final Duration REPLY_PERIOD = Duration.ofHours(24);
	private static final Duration SENT_RETENTION = Duration.ofDays(7);

	private final MatchProposalRepository proposals;
	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final UserRepository users;
	private final MatchCreationService creation;
	private final MatchApplicationEligibility eligibility;
	private final Clock clock;
	private final ApplicationEventPublisher events;

	@Transactional
	public MatchProposalResponse propose(Long userId, MatchProposalCreateRequest request) {
		if ((request.matchId() == null) == (request.newMatch() == null)) {
			throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_MATCH_REQUIRED);
		}
		User host = users.findByIdForUpdate(userId).orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
		if (!host.isOnboardingCompleted()) {
			throw new GeneralException(MatchErrorStatus.MATCH_PROPOSAL_ONBOARDING_REQUIRED);
		}
		User recipient = findRecipient(userId, request.recipientUserId());
		Match match = request.newMatch() == null
				? lockHostedMatch(userId, request.matchId()) : openMatch(host, request.newMatch());
		Instant now = now();
		eligibility.proposalBlockReason(match, recipient, now).ifPresent(reason -> {
			throw new GeneralException(reason);
		});
		closeLastProposal(match, recipient, now);
		MatchProposal proposal = proposals.saveAndFlush(
				MatchProposal.create(match, recipient, messageOf(request), replyDueAt(match, now)));
		events.publishEvent(new MatchEvent.ProposalReceived(proposal.getId()));
		return MatchProposalResponse.from(proposal);
	}

	@Transactional
	public MatchProposalResponse reject(Long userId, Long proposalId) {
		MatchProposal proposal = lockReceived(userId, proposalId);
		proposal.reject(now());
		events.publishEvent(new MatchEvent.ProposalRejected(proposalId));
		return MatchProposalResponse.from(proposal);
	}

	@Transactional
	public MatchProposalResponse cancelRejection(Long userId, Long proposalId) {
		Match match = proposals.findMatchIdByIdAndRecipientId(proposalId, userId).flatMap(matches::findByIdForShare)
				.orElseThrow(() -> new GeneralException(MatchProposalErrorStatus.PROPOSAL_NOT_FOUND));
		MatchProposal proposal = lockReceived(userId, proposalId);
		Instant now = now();
		proposal.cancelRejection(now);
		MatchApplicationEligibility.closedReason(match, now).ifPresent(reason -> {
			throw new GeneralException(reason);
		});
		events.publishEvent(new MatchEvent.ProposalRejectionCanceled(proposalId));
		return MatchProposalResponse.from(proposal);
	}

	@Transactional(readOnly = true)
	public PageResponse<ReceivedProposalResponse> received(Long userId, int page, int size) {
		Instant now = now();
		Page<MatchProposal> received = proposals.findReceived(userId, now, PageRequest.of(page, size));
		Map<Long, List<User>> participants = findParticipants(received);
		return PageResponse.from(received.map(proposal -> ReceivedProposalResponse.from(proposal,
				participants.getOrDefault(proposal.getMatch().getId(), List.of()), monthOf(now), now)));
	}

	@Transactional(readOnly = true)
	public PageResponse<SentProposalResponse> sent(Long userId, int page, int size) {
		Instant now = now();
		Page<MatchProposal> sent = proposals.findSent(userId, now.minus(SENT_RETENTION), PageRequest.of(page, size));
		Map<Long, List<User>> participants = findParticipants(sent);
		return PageResponse.from(sent.map(proposal -> SentProposalResponse.from(proposal,
				participants.getOrDefault(proposal.getMatch().getId(), List.of()).size(), monthOf(now), now)));
	}

	private MatchProposal lockReceived(Long userId, Long proposalId) {
		return proposals.findByIdAndRecipientIdForUpdate(proposalId, userId)
				.orElseThrow(() -> new GeneralException(MatchProposalErrorStatus.PROPOSAL_NOT_FOUND));
	}

	private Map<Long, List<User>> findParticipants(Page<MatchProposal> page) {
		if (page.isEmpty()) {
			return Map.of();
		}
		List<Long> matchIds = page.stream().map(proposal -> proposal.getMatch().getId()).distinct().toList();
		return applications.findAllWithApplicantByMatchIdsAndStatuses(matchIds, MatchApplicationStatus.SEAT_OCCUPYING)
				.stream()
				.collect(Collectors.groupingBy(application -> application.getMatch().getId(),
						Collectors.mapping(MatchApplication::getApplicant, Collectors.toList())));
	}

	private User findRecipient(Long userId, Long recipientId) {
		if (recipientId.equals(userId)) {
			throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_TO_SELF);
		}
		User recipient = users.findById(recipientId).filter(User::isOnboardingCompleted)
				.orElseThrow(() -> new GeneralException(UserErrorStatus.USER_NOT_FOUND));
		if (!recipient.canReceiveProposals()) {
			throw new GeneralException(MatchProposalErrorStatus.RECIPIENT_NOT_ACCEPTING_PROPOSALS);
		}
		return recipient;
	}

	private Match lockHostedMatch(Long userId, Long matchId) {
		Long hostId = matches.findHostIdById(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		if (!hostId.equals(userId)) {
			throw new GeneralException(MatchErrorStatus.MATCH_PROPOSAL_NOT_HOST);
		}
		return matches.findByIdForUpdate(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
	}

	private Match openMatch(User host, NewMatch newMatch) {
		return creation.open(host.getId(), newMatch.reservation(),
				MatchCreationRules.proposalRecruitment(newMatch, host.getGender()), newMatch.ranked());
	}

	private void closeLastProposal(Match match, User recipient, Instant now) {
		proposals.findUnexpiredForUpdate(match.getId(), recipient.getId()).ifPresent(previous -> {
			MatchProposalStatus status = previous.statusAt(now);
			if (status == MatchProposalStatus.REJECTED) {
				throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_REJECTED);
			}
			if (status == MatchProposalStatus.PENDING) {
				throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_DUPLICATED);
			}
			previous.expire(now);
			proposals.flush();
		});
	}

	private static String messageOf(MatchProposalCreateRequest request) {
		return request.message() == null || request.message().isBlank() ? null : request.message().strip();
	}

	private static Instant replyDueAt(Match match, Instant now) {
		Instant dueAt = now.plus(REPLY_PERIOD);
		Instant finalDeadline = MatchApplicationEligibility.finalDeadline(match);
		return dueAt.isBefore(finalDeadline) ? dueAt : finalDeadline;
	}

	private static YearMonth monthOf(Instant now) {
		return YearMonth.from(now.atZone(TimeConfig.SERVICE_ZONE));
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
