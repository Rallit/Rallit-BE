package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.rallit.domain.admin.entity.AdminAccessLog;
import com.rallit.domain.admin.enums.AdminAccessAction;
import com.rallit.domain.admin.repository.AdminAccessLogRepository;
import com.rallit.domain.match.dto.request.MatchApplicationDepositorNameRequest;
import com.rallit.domain.match.dto.request.MatchApplicationPaymentInfoRequest;
import com.rallit.domain.match.dto.response.AdminPaymentResponse;
import com.rallit.domain.match.dto.response.MatchApplicationPaymentResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationExpireReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.exception.MatchApplicationErrorStatus;
import com.rallit.domain.match.exception.MatchApplicationPaymentNotAwaitingException;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchPaymentService {

	private final MatchApplicationRepository applications;
	private final MatchRepository matches;
	private final MatchProposalRepository proposals;
	private final UserRepository users;
	private final AdminAccessLogRepository accessLogs;
	private final MatchApplicationEligibility eligibility;
	private final MatchVacancyHandler vacancyHandler;
	private final Clock clock;
	private final ApplicationEventPublisher events;

	@Transactional
	public MatchApplicationPaymentResponse submitPaymentInfo(Long userId, Long applicationId,
			MatchApplicationPaymentInfoRequest request) {
		MatchApplication application = lockOwnApplication(userId, applicationId);
		application.submitPaymentInfo(request.name().strip(), request.phone(), now());
		return MatchApplicationPaymentResponse.from(application);
	}

	@Transactional
	public MatchApplicationPaymentResponse changeDepositorName(Long userId, Long applicationId,
			MatchApplicationDepositorNameRequest request) {
		MatchApplication application = lockOwnApplication(userId, applicationId);
		application.changeDepositorName(request.depositorName().strip(), now());
		return MatchApplicationPaymentResponse.from(application);
	}

	@Transactional
	public MatchApplicationPaymentResponse report(Long userId, Long applicationId) {
		Match match = applications.findMatchIdByIdAndApplicantId(applicationId, userId).flatMap(matches::findByIdForUpdate)
				.orElseThrow(() -> new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_FOUND));
		MatchApplication application = lockOwnApplication(userId, applicationId);
		Instant now = now();
		if (eligibility.hasOpenSeat(match, application.getApplicantGender())) {
			application.reportPayment(now);
		} else {
			application.reportPaymentWithoutSeat(now);
			events.publishEvent(new MatchEvent.ApplicationExpired(applicationId,
					MatchApplicationExpireReason.RECRUITMENT_FILLED_AFTER_REPORT));
		}
		return MatchApplicationPaymentResponse.from(application);
	}

	@Transactional
	public PageResponse<AdminPaymentResponse> awaiting(Long adminId, String ipAddress, int page, int size) {
		Page<MatchApplication> awaiting = applications.findAwaitingPayment(MatchApplicationStatus.AWAITING_PAYMENT,
				PageRequest.of(page, size));
		Instant now = now();
		awaiting.forEach(application -> recordAccess(adminId, ipAddress, AdminAccessAction.PAYMENT_LIST_VIEW,
				application, now));
		return PageResponse.from(awaiting.map(AdminPaymentResponse::from));
	}

	@Transactional
	public MatchApplicationPaymentResponse confirm(Long adminId, String ipAddress, Long applicationId) {
		Match match = lockMatchOf(applicationId);
		MatchApplication application = lockApplication(applicationId, match);
		if (!MatchApplicationStatus.AWAITING_PAYMENT.contains(application.getStatus())) {
			throw new MatchApplicationPaymentNotAwaitingException();
		}
		Instant now = now();
		if (match.getStatus() != MatchStatus.RECRUITING && match.getStatus() != MatchStatus.CONFIRMED) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_RECRUITING);
		}
		if (!now.isBefore(match.getCourtSlot().getStartsAt())) {
			throw new GeneralException(MatchApplicationErrorStatus.PAYMENT_CONFIRM_CLOSED);
		}
		Gender gender = application.getApplicantGender();
		if (!MatchApplicationStatus.SEAT_OCCUPYING.contains(application.getStatus())
				&& !eligibility.hasOpenSeat(match, gender)) {
			throw new GeneralException(MatchApplicationErrorStatus.SEAT_UNAVAILABLE);
		}
		application.confirmPayment(users.getReferenceById(adminId), now);
		recordAccess(adminId, ipAddress, AdminAccessAction.PAYMENT_CONFIRM, application, now);
		events.publishEvent(new MatchEvent.PaymentConfirmed(applicationId));
		if (confirmedCount(match, gender) >= MatchApplicationEligibility.recruitCount(match, gender)) {
			expireUnconfirmed(match, gender, now);
		}
		if (match.confirmIfFilled(confirmedCount(match, Gender.MALE), confirmedCount(match, Gender.FEMALE), now)) {
			proposals.findAllByMatchIdAndStatusForUpdate(match.getId(), MatchProposalStatus.PENDING)
					.forEach(proposal -> proposal.expire(now));
			events.publishEvent(new MatchEvent.MatchConfirmed(match.getId()));
		}
		return MatchApplicationPaymentResponse.from(application);
	}

	@Transactional
	public MatchApplicationPaymentResponse rejectReport(Long adminId, String ipAddress, Long applicationId) {
		Match match = lockMatchOf(applicationId);
		MatchApplication application = lockApplication(applicationId, match);
		Instant now = now();
		boolean matchConfirmed = match.getStatus() == MatchStatus.CONFIRMED;
		application.rejectPaymentReport(now);
		recordAccess(adminId, ipAddress, AdminAccessAction.PAYMENT_REJECT, application, now);
		if (application.getStatus() == MatchApplicationStatus.EXPIRED) {
			events.publishEvent(
					new MatchEvent.ApplicationExpired(applicationId, MatchApplicationExpireReason.PAYMENT_NOT_RECEIVED));
		}
		if (matchConfirmed) {
			events.publishEvent(new MatchEvent.ReportRejectedAfterMatchConfirmed(applicationId));
			vacancyHandler.handle(match, now);
		}
		return MatchApplicationPaymentResponse.from(application);
	}

	private void recordAccess(Long adminId, String ipAddress, AdminAccessAction action, MatchApplication application,
			Instant now) {
		accessLogs.save(new AdminAccessLog(adminId, ipAddress, action, application, now));
	}

	private MatchApplication lockOwnApplication(Long userId, Long applicationId) {
		return applications.findByIdAndApplicantIdForUpdate(applicationId, userId)
				.orElseThrow(() -> new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_FOUND));
	}

	private Match lockMatchOf(Long applicationId) {
		return applications.findMatchIdById(applicationId).flatMap(matches::findByIdForUpdate)
				.orElseThrow(() -> new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_FOUND));
	}

	private MatchApplication lockApplication(Long applicationId, Match match) {
		return applications.findByIdAndMatchIdForUpdate(applicationId, match.getId())
				.orElseThrow(() -> new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_FOUND));
	}

	private void expireUnconfirmed(Match match, Gender gender, Instant now) {
		applications.findAllByMatchIdAndApplicantGenderAndStatusInForUpdate(match.getId(), gender,
				MatchApplicationStatus.UNCONFIRMED).forEach(application -> {
					application.expire(MatchApplicationExpireReason.RECRUITMENT_FILLED, now);
					events.publishEvent(new MatchEvent.ApplicationExpired(application.getId(),
							MatchApplicationExpireReason.RECRUITMENT_FILLED));
				});
	}

	private int confirmedCount(Match match, Gender gender) {
		return (int) applications.countByMatchIdAndApplicantGenderAndStatusIn(match.getId(), gender,
				List.of(MatchApplicationStatus.CONFIRMED));
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
