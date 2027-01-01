package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import com.rallit.domain.match.dto.response.HostMatchApplicationListResponse;
import com.rallit.domain.match.dto.response.MatchApplicationAcceptResponse;
import com.rallit.domain.match.dto.response.MatchApplicationCancelResponse;
import com.rallit.domain.match.dto.response.MatchApplicationCreateResponse;
import com.rallit.domain.match.dto.response.MatchApplicationDetailResponse;
import com.rallit.domain.match.dto.response.MatchApplicationRejectResponse;
import com.rallit.domain.match.dto.response.MyMatchApplicationListItemResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.exception.MatchApplicationErrorStatus;
import com.rallit.domain.match.exception.MatchApplicationNotCancelableException;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationConstraintViolations;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchApplicationRepository.MatchApplicationCount;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.PaymentAccountProperties;
import com.rallit.global.config.TimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchApplicationService {

	private static final Duration CLOSED_APPLICATION_VISIBLE_PERIOD = Duration.ofDays(7);

	private static final Duration ACCEPT_PERIOD = Duration.ofHours(24);

	private final MatchApplicationRepository matchApplicationRepository;
	private final MatchRepository matchRepository;
	private final MatchProposalRepository matchProposalRepository;
	private final UserRepository userRepository;
	private final Clock clock;
	private final MatchApplicationEligibility eligibility;
	private final ApplicationEventPublisher events;
	private final PaymentAccountProperties paymentAccount;

	@Transactional
	public MatchApplicationCreateResponse apply(Long userId, Long matchId) {
		User applicant = userRepository.findById(userId)
				.orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
		if (!applicant.isOnboardingCompleted()) {
			throw new GeneralException(MatchApplicationErrorStatus.ONBOARDING_REQUIRED);
		}
		Match match = matchRepository.findByIdForShare(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		Instant now = now();
		eligibility.blockReason(match, applicant, now).ifPresent(reason -> {
			throw new GeneralException(reason);
		});
		MatchApplication application = saveOngoing(MatchApplication.create(match, applicant, now,
				MatchApplicationEligibility.dueAt(match, now, ACCEPT_PERIOD)));
		events.publishEvent(new MatchEvent.ApplicationReceived(application.getId()));
		return MatchApplicationCreateResponse.from(application);
	}

	@Transactional(readOnly = true)
	public PageResponse<MyMatchApplicationListItemResponse> getMyScheduledApplications(Long userId, LocalDate date, int page,
			int size) {
		LocalDate day = date == null ? LocalDate.ofInstant(clock.instant(), TimeConfig.SERVICE_ZONE) : date;
		Instant from = day.atStartOfDay(TimeConfig.SERVICE_ZONE).toInstant();
		Instant to = date == null ? null : day.plusDays(1).atStartOfDay(TimeConfig.SERVICE_ZONE).toInstant();
		return listResponse(matchApplicationRepository.findScheduledByApplicantId(userId,
				MatchApplicationStatus.ACTIVE, from, to, PageRequest.of(page, size)));
	}

	@Transactional(readOnly = true)
	public PageResponse<MyMatchApplicationListItemResponse> getMyClosedApplications(Long userId, int page, int size) {
		return listResponse(matchApplicationRepository.findClosedByApplicantId(userId,
				MatchApplicationStatus.CLOSED, now().minus(CLOSED_APPLICATION_VISIBLE_PERIOD),
				PageRequest.of(page, size)));
	}

	@Transactional(readOnly = true)
	public MatchApplicationDetailResponse getApplication(Long userId, Long applicationId) {
		MatchApplication application = matchApplicationRepository.findDetailByIdAndApplicantId(applicationId, userId)
				.orElseThrow(() -> new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_FOUND));
		List<MatchApplication> confirmedApplications = application.getStatus() == MatchApplicationStatus.CONFIRMED
				? matchApplicationRepository.findAllWithApplicantByMatchIdAndStatusIn(application.getMatch().getId(),
						List.of(MatchApplicationStatus.CONFIRMED))
				: List.of();
		Boolean seatAvailable = application.getStatus() == MatchApplicationStatus.PAYMENT_PENDING
				? hasOpenSeat(application.getMatch(), application.getApplicantGender()) : null;
		return MatchApplicationDetailResponse.of(application, confirmedApplications, seatAvailable, paymentAccount);
	}

	@Transactional
	public MatchApplicationCancelResponse cancel(Long userId, Long applicationId, MatchApplicationCancelReason reason) {
		if (reason == MatchApplicationCancelReason.MATCH_CANCELED) {
			throw new GeneralException(MatchApplicationErrorStatus.INVALID_CANCEL_REASON);
		}
		Match match = matchApplicationRepository.findMatchIdByIdAndApplicantId(applicationId, userId)
				.flatMap(matchRepository::findByIdForUpdate)
				.orElseThrow(() -> new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_FOUND));
		MatchApplication application = matchApplicationRepository.findByIdAndApplicantIdForUpdate(applicationId, userId)
				.orElseThrow(() -> new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_FOUND));
		boolean confirmed = application.getStatus() == MatchApplicationStatus.CONFIRMED;
		Instant now = now();
		try {
			application.cancel(reason, now);
		} catch (MatchApplicationNotCancelableException failure) {
			throw new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_CANCELABLE, failure);
		}
		if (confirmed) {
			if (MatchApplicationEligibility.isWithinRecruitmentWindow(match, now)) {
				match.reopenIfFilled();
			}
			events.publishEvent(new MatchEvent.ParticipationCanceled(applicationId));
		}
		return MatchApplicationCancelResponse.from(application);
	}

	@Transactional(readOnly = true)
	public HostMatchApplicationListResponse getHostApplications(Long userId, Long matchId) {
		Match match = matchRepository.findDetailById(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		validateHost(match.getHost().getId(), userId);
		Instant now = clock.instant();
		return HostMatchApplicationListResponse.of(match,
				matchApplicationRepository.findAllWithApplicantByMatchIdAndStatusIn(matchId,
						match.getStatus() == MatchStatus.CANCELED
								? List.of(MatchApplicationStatus.CANCELED) : MatchApplicationStatus.ACTIVE),
				YearMonth.from(now.atZone(TimeConfig.SERVICE_ZONE)), now);
	}

	@Transactional
	public MatchApplicationAcceptResponse accept(Long userId, Long matchId, Long applicationId) {
		validateHost(findHostId(matchId), userId);
		Match match = matchRepository.findByIdForUpdate(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		MatchApplication application = findPendingApplicationForUpdate(matchId, applicationId);
		Instant now = now();
		validateRecruiting(match, now);
		validateSeatAvailable(match, application);
		application.accept(now, MatchApplicationEligibility.paymentDueAt(match, now));
		findWaitingProposal(application, now).ifPresent(proposal -> proposal.accept(now));
		events.publishEvent(new MatchEvent.ApplicationAccepted(applicationId));
		return MatchApplicationAcceptResponse.from(application);
	}

	@Transactional
	public MatchApplicationRejectResponse reject(Long userId, Long matchId, Long applicationId) {
		validateHost(findHostId(matchId), userId);
		matchRepository.findByIdForShare(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		MatchApplication application = findPendingApplicationForUpdate(matchId, applicationId);
		Instant now = now();
		application.reject(now);
		findWaitingProposal(application, now).ifPresent(proposal -> proposal.expire(now));
		events.publishEvent(new MatchEvent.ApplicationRejected(applicationId));
		return MatchApplicationRejectResponse.from(application);
	}

	@Transactional
	public MatchApplicationRejectResponse cancelRejection(Long userId, Long matchId, Long applicationId) {
		validateHost(findHostId(matchId), userId);
		Match match = matchRepository.findByIdForShare(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		MatchApplication application = matchApplicationRepository.findByIdAndMatchIdForUpdate(applicationId, matchId)
				.orElseThrow(() -> new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_FOUND));
		Instant now = now();
		application.cancelRejection(now);
		saveOngoing(application);
		validateRecruiting(match, now);
		validateSeatAvailable(match, application);
		events.publishEvent(new MatchEvent.ApplicationRejectionCanceled(applicationId));
		return MatchApplicationRejectResponse.from(application);
	}

	private MatchApplication saveOngoing(MatchApplication application) {
		try {
			return matchApplicationRepository.saveAndFlush(application);
		} catch (DataIntegrityViolationException failure) {
			if (!MatchApplicationConstraintViolations.isActiveApplicationConflict(failure)) {
				throw failure;
			}
			throw new GeneralException(MatchApplicationErrorStatus.APPLICATION_DUPLICATED, failure);
		}
	}

	private Optional<MatchProposal> findWaitingProposal(MatchApplication application, Instant now) {
		return matchProposalRepository.findActiveForUpdate(application.getMatch().getId(),
						application.getApplicant().getId())
				.filter(proposal -> proposal.statusAt(now) == MatchProposalStatus.PENDING);
	}

	private Long findHostId(Long matchId) {
		return matchRepository.findHostIdById(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
	}

	private void validateHost(Long hostId, Long userId) {
		if (!hostId.equals(userId)) {
			throw new GeneralException(MatchApplicationErrorStatus.NOT_MATCH_HOST);
		}
	}

	private MatchApplication findPendingApplicationForUpdate(Long matchId, Long applicationId) {
		MatchApplication application = matchApplicationRepository.findByIdAndMatchIdForUpdate(applicationId, matchId)
				.orElseThrow(() -> new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_FOUND));
		application.validatePending();
		return application;
	}

	private void validateRecruiting(Match match, Instant now) {
		if (match.getStatus() != MatchStatus.RECRUITING) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_RECRUITING);
		}
		if (!MatchApplicationEligibility.isWithinRecruitmentWindow(match, now)) {
			throw new GeneralException(MatchErrorStatus.MATCH_RECRUITMENT_CLOSED);
		}
	}

	private void validateSeatAvailable(Match match, MatchApplication application) {
		if (!hasOpenSeat(match, application.getApplicantGender())) {
			throw new GeneralException(MatchApplicationErrorStatus.SEAT_UNAVAILABLE);
		}
	}

	private boolean hasOpenSeat(Match match, Gender gender) {
		int recruitCount = gender == Gender.MALE ? match.getMaleRecruitCount() : match.getFemaleRecruitCount();
		return matchApplicationRepository.countByMatchIdAndApplicantGenderAndStatusIn(match.getId(), gender,
				MatchApplicationStatus.SEAT_OCCUPYING) < recruitCount;
	}

	private PageResponse<MyMatchApplicationListItemResponse> listResponse(Page<MatchApplication> applications) {
		Map<Long, Long> counts = occupiedSeatCounts(applications.getContent());
		return PageResponse.from(applications.map(
				application -> MyMatchApplicationListItemResponse.of(application, counts)));
	}

	private Map<Long, Long> occupiedSeatCounts(List<MatchApplication> applications) {
		if (applications.isEmpty()) {
			return Map.of();
		}
		List<Long> matchIds = applications.stream().map(application -> application.getMatch().getId()).toList();
		return matchApplicationRepository.countByMatchIdsAndStatuses(matchIds,
						MatchApplicationStatus.SEAT_OCCUPYING)
				.stream()
				.collect(Collectors.toMap(MatchApplicationCount::getMatchId, MatchApplicationCount::getCount));
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
