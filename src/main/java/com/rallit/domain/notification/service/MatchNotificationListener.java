package com.rallit.domain.notification.service;

import java.time.Instant;
import java.util.List;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class MatchNotificationListener {

	private final NotificationRepository notifications;
	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final MatchProposalRepository proposals;
	private final NotificationWriter writer;

	@EventListener
	public void on(MatchEvent.ApplicationReceived event) {
		MatchApplication application = applications.getReferenceById(event.applicationId());
		notifyHost(NotificationType.APPLICATION_RECEIVED, application,
				application.getApplicant().getNickname() + "님이 매치를 신청했어요");
	}

	@EventListener
	public void on(MatchEvent.ApplicationAccepted event) {
		MatchApplication application = applications.getReferenceById(event.applicationId());
		writer.save(Notification.of(NotificationType.APPLICATION_ACCEPTED, application.getApplicant(), application,
				"호스트가 신청을 수락했어요", MatchNotificationText.paymentDue(application.getPaymentDueAt())));
	}

	@EventListener
	public void on(MatchEvent.ApplicationRejected event) {
		notifyApplicant(NotificationType.APPLICATION_REJECTED, applications.getReferenceById(event.applicationId()),
				"호스트가 신청을 거절했어요");
	}

	@EventListener
	public void on(MatchEvent.ApplicationRejectionCanceled event) {
		notifications.deleteByDedupeKey(
				Notification.dedupeKey(NotificationType.APPLICATION_REJECTED, event.applicationId()));
	}

	@EventListener
	public void on(MatchEvent.ApplicationExpired event) {
		notifyApplicant(NotificationType.APPLICATION_EXPIRED, applications.getReferenceById(event.applicationId()),
				switch (event.reason()) {
					case ACCEPT_DUE_PASSED -> "호스트가 기한 안에 신청을 수락하지 않았어요";
					case PAYMENT_DUE_PASSED -> "입금 기한이 지나 신청이 만료됐어요";
					case PAYMENT_NOT_RECEIVED -> "입금이 확인되지 않아 신청이 만료됐어요";
					case MATCH_STARTED -> "경기 전까지 입금을 확인하지 못해 신청이 만료됐어요";
					case RECRUITMENT_FILLED -> "모집 인원이 다 차서 신청이 만료됐어요";
					case RECRUITMENT_FILLED_AFTER_REPORT -> "자리가 먼저 차서 신청이 만료됐어요. 보낸 참가비는 환불해 드려요";
					case CONFIRMED_WITH_CURRENT_PLAYERS -> "호스트가 지금 인원으로 매치를 확정해 신청이 만료됐어요";
				});
	}

	@EventListener
	public void on(MatchEvent.PaymentConfirmed event) {
		notifyApplicant(NotificationType.PARTICIPATION_CONFIRMED, applications.getReferenceById(event.applicationId()),
				"참가가 확정됐어요");
	}

	@EventListener
	public void on(MatchEvent.ParticipationCanceled event) {
		MatchApplication application = applications.getReferenceById(event.applicationId());
		notifyHost(NotificationType.PARTICIPATION_CANCELED, application,
				application.getApplicant().getNickname() + "님이 참가를 취소했어요");
	}

	@EventListener
	public void on(MatchEvent.ReportRejectedAfterMatchConfirmed event) {
		MatchApplication application = applications.getReferenceById(event.applicationId());
		notifyHost(NotificationType.PARTICIPATION_CANCELED, application,
				application.getApplicant().getNickname() + "님의 입금이 확인되지 않아 자리가 비었어요");
	}

	@EventListener
	public void on(MatchEvent.MatchConfirmed event) {
		notifyConfirmedParticipants(event.matchId(), null);
	}

	@EventListener
	public void on(MatchEvent.MatchCanceled event) {
		notifyCanceledApplicants(event.matchId());
	}

	@EventListener
	public void on(MatchEvent.MatchConfirmedAtFinalDeadline event) {
		Match match = matches.getReferenceById(event.matchId());
		notifyConfirmedParticipants(match.getId(), match.getCourtSlot().getStartsAt());
		notifyHost(NotificationType.MATCH_CONFIRMED, match, "경기 2시간 전이라 지금 인원으로 매치가 확정됐어요");
	}

	@EventListener
	public void on(MatchEvent.MatchCanceledAtFinalDeadline event) {
		notifyHost(NotificationType.MATCH_CANCELED, matches.getReferenceById(event.matchId()),
				"경기 2시간 전까지 확정된 참가자가 없어 매치가 취소됐어요");
	}

	@EventListener
	public void on(MatchEvent.MatchCanceledWithoutParticipants event) {
		notifyHost(NotificationType.MATCH_CANCELED, matches.getReferenceById(event.matchId()),
				"남은 참가자가 없어 매치가 취소됐어요");
	}

	@EventListener
	public void on(MatchEvent.ProposalReceived event) {
		MatchProposal proposal = proposals.getReferenceById(event.proposalId());
		writer.save(Notification.of(NotificationType.PROPOSAL_RECEIVED, proposal.getRecipient(), proposal,
				"새로운 제안이 도착했어요", MatchNotificationText.summary(proposal.getMatch())));
	}

	@EventListener
	public void on(MatchEvent.ProposalAccepted event) {
		notifyProposer(NotificationType.PROPOSAL_ACCEPTED, event.proposalId(), "님이 제안을 수락했어요");
	}

	@EventListener
	public void on(MatchEvent.ProposalRejected event) {
		notifyProposer(NotificationType.PROPOSAL_REJECTED, event.proposalId(), "님이 제안을 거절했어요");
	}

	@EventListener
	public void on(MatchEvent.ProposalRejectionCanceled event) {
		notifications.deleteByDedupeKey(
				Notification.dedupeKey(NotificationType.PROPOSAL_REJECTED, event.proposalId()));
	}

	private void notifyProposer(NotificationType type, Long proposalId, String reply) {
		MatchProposal proposal = proposals.getReferenceById(proposalId);
		Match match = proposal.getMatch();
		writer.save(Notification.of(type, match.getHost(), proposal, proposal.getRecipient().getNickname() + reply,
				MatchNotificationText.summary(match)));
	}

	private void notifyConfirmedParticipants(Long matchId, Instant pushUntil) {
		applications.findAllWithApplicantByMatchIdAndStatusIn(matchId, List.of(MatchApplicationStatus.CONFIRMED))
				.forEach(application -> notifyApplicant(NotificationType.MATCH_CONFIRMED, application, "매치가 확정됐어요",
						pushUntil));
	}

	private void notifyCanceledApplicants(Long matchId) {
		applications.findAllWithApplicantByMatchIdAndStatusIn(matchId, List.of(MatchApplicationStatus.CANCELED))
				.stream()
				.filter(application -> application.getCancelReason() == MatchApplicationCancelReason.MATCH_CANCELED)
				.forEach(application -> notifyApplicant(NotificationType.MATCH_CANCELED, application, "매치가 취소됐어요"));
	}

	private void notifyHost(NotificationType type, Match match, String title) {
		Instant startsAt = match.getCourtSlot().getStartsAt();
		writer.save(Notification.of(type, match.getHost(), match, null, title, MatchNotificationText.summary(match),
				Notification.dedupeKey(type.name(), match.getId(), match.getHost().getId(), startsAt)), startsAt);
	}

	private void notifyHost(NotificationType type, MatchApplication application, String title) {
		Match match = application.getMatch();
		writer.save(Notification.of(type, match.getHost(), application, title, MatchNotificationText.summary(match)));
	}

	private void notifyApplicant(NotificationType type, MatchApplication application, String title) {
		notifyApplicant(type, application, title, null);
	}

	private void notifyApplicant(NotificationType type, MatchApplication application, String title, Instant pushUntil) {
		writer.save(Notification.of(type, application.getApplicant(), application, title,
				MatchNotificationText.summary(application.getMatch())), pushUntil);
	}
}
