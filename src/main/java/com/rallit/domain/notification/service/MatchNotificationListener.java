package com.rallit.domain.notification.service;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.notification.event.NotificationSaved;
import com.rallit.domain.notification.repository.NotificationRepository;
import com.rallit.global.config.TimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class MatchNotificationListener {

	private static final DateTimeFormatter STARTS_AT = DateTimeFormatter.ofPattern("M.d(E) H'시'", Locale.KOREAN)
			.withZone(TimeConfig.SERVICE_ZONE);

	private final NotificationRepository notifications;
	private final MatchApplicationRepository applications;
	private final MatchProposalRepository proposals;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	@EventListener
	public void on(MatchEvent.ApplicationReceived event) {
		MatchApplication application = applications.getReferenceById(event.applicationId());
		notifyHost(NotificationType.APPLICATION_RECEIVED, application,
				application.getApplicant().getNickname() + "님이 매치를 신청했어요");
	}

	@EventListener
	public void on(MatchEvent.ApplicationAccepted event) {
		notifyApplicant(NotificationType.APPLICATION_ACCEPTED, applications.getReferenceById(event.applicationId()),
				"호스트가 신청을 수락했어요");
	}

	@EventListener
	public void on(MatchEvent.ApplicationRejected event) {
		notifyApplicant(NotificationType.APPLICATION_REJECTED, applications.getReferenceById(event.applicationId()),
				"호스트가 신청을 거절했어요");
	}

	@EventListener
	public void on(MatchEvent.ParticipationCanceled event) {
		MatchApplication application = applications.getReferenceById(event.applicationId());
		notifyHost(NotificationType.PARTICIPATION_CANCELED, application,
				application.getApplicant().getNickname() + "님이 참가를 취소했어요");
	}

	@EventListener
	public void on(MatchEvent.MatchConfirmed event) {
		applications.findAllWithApplicantByMatchIdAndStatusIn(event.matchId(), List.of(MatchApplicationStatus.CONFIRMED))
				.forEach(application -> notifyApplicant(NotificationType.MATCH_CONFIRMED, application, "매치가 확정됐어요"));
	}

	@EventListener
	public void on(MatchEvent.MatchCanceled event) {
		applications.findAllWithApplicantByMatchIdAndStatusIn(event.matchId(), List.of(MatchApplicationStatus.CANCELED))
				.stream()
				.filter(application -> application.getCancelReason() == MatchApplicationCancelReason.MATCH_CANCELED)
				.forEach(application -> notifyApplicant(NotificationType.MATCH_CANCELED, application, "매치가 취소됐어요"));
	}

	@EventListener
	public void on(MatchEvent.ProposalReceived event) {
		MatchProposal proposal = proposals.getReferenceById(event.proposalId());
		save(Notification.of(NotificationType.PROPOSAL_RECEIVED, proposal.getRecipient(), proposal,
				"새로운 제안이 도착했어요", summary(proposal.getMatch())));
	}

	@EventListener
	public void on(MatchEvent.ProposalRejected event) {
		MatchProposal proposal = proposals.getReferenceById(event.proposalId());
		save(Notification.of(NotificationType.PROPOSAL_REJECTED, proposal.getMatch().getHost(), proposal,
				proposal.getRecipient().getNickname() + "님이 제안을 거절했어요", summary(proposal.getMatch())));
	}

	@EventListener
	public void on(MatchEvent.ProposalRejectionCanceled event) {
		notifications.deleteByDedupeKey(
				Notification.dedupeKey(NotificationType.PROPOSAL_REJECTED, event.proposalId()));
	}

	private void notifyHost(NotificationType type, MatchApplication application, String title) {
		Match match = application.getMatch();
		save(Notification.of(type, match.getHost(), application, title, summary(match)));
	}

	private void notifyApplicant(NotificationType type, MatchApplication application, String title) {
		save(Notification.of(type, application.getApplicant(), application, title, summary(application.getMatch())));
	}

	private void save(Notification notification) {
		if (notifications.saveIfAbsent(notification, clock.instant().truncatedTo(ChronoUnit.MICROS)) == 1) {
			events.publishEvent(new NotificationSaved(notifications.findIdByDedupeKey(notification.getDedupeKey())));
		}
	}

	private static String summary(Match match) {
		var slot = match.getCourtSlot();
		return STARTS_AT.format(slot.getStartsAt()) + " · " + slot.getCourt().getName();
	}
}
