package com.rallit.domain.notification.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchApplicationEligibility;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.notification.repository.ScheduledNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PaymentDueReminder implements ScheduledNotification {

	private static final Duration LEAD = Duration.ofHours(3);

	private final ScheduledNotificationRepository due;
	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final MatchApplicationEligibility eligibility;
	private final NotificationWriter writer;
	private final Clock clock;

	@Override
	public NotificationType type() {
		return NotificationType.PAYMENT_DUE_SOON;
	}

	@Override
	public Map<String, Long> findDueMatchIdsByDedupeKey() {
		Instant now = now();
		Map<String, Long> matchIds = new LinkedHashMap<>();
		due.findPaymentsDueBetween(now, now.plus(LEAD)).stream()
				.filter(payment -> isDue(now, payment.getAcceptedAt(), payment.getPaymentDueAt()))
				.forEach(payment -> matchIds.put(Notification.dedupeKey(type(), payment.getApplicationId()),
						payment.getMatchId()));
		return matchIds;
	}

	@Override
	@Transactional(timeout = TIMEOUT_SECONDS)
	public void send(Long matchId) {
		Match match = matches.findByIdForUpdate(matchId).orElseThrow();
		Instant now = now();
		applications.findAllByMatchIdAndStatusInForUpdate(matchId, List.of(MatchApplicationStatus.PAYMENT_PENDING))
				.stream()
				.filter(application -> isDue(now, application.getAcceptedAt(), application.getPaymentDueAt())
						&& eligibility.hasOpenSeat(match, application.getApplicantGender()))
				.forEach(application -> writer.save(Notification.of(type(), application.getApplicant(), application,
						"입금하지 않으면 신청이 취소돼요", MatchNotificationText.paymentDue(application.getPaymentDueAt())),
						application.getPaymentDueAt()));
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}

	private static boolean isDue(Instant now, Instant acceptedAt, Instant paymentDueAt) {
		Instant remindAt = paymentDueAt.minus(LEAD);
		return !now.isBefore(remindAt) && now.isBefore(paymentDueAt) && !acceptedAt.isAfter(remindAt);
	}
}
