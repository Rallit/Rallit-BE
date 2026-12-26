package com.rallit.domain.notification.entity;

import java.time.Instant;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.notification.enums.NotificationCategory;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.user.entity.User;
import com.rallit.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "notification")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "recipient_user_id", nullable = false)
	private User recipient;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "match_id")
	private Match match;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "match_application_id")
	private MatchApplication application;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "match_proposal_id")
	private MatchProposal proposal;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private NotificationType type;

	@Column(nullable = false, length = 100)
	private String title;

	@Column(nullable = false, length = 500)
	private String body;

	@Column(unique = true, length = 200)
	private String dedupeKey;

	private Instant readAt;

	private Notification(NotificationType type, User recipient, Match match, MatchApplication application,
			MatchProposal proposal, String title, String body, String dedupeKey) {
		this.type = type;
		this.recipient = recipient;
		this.match = match;
		this.application = application;
		this.proposal = proposal;
		this.title = title;
		this.body = body;
		this.dedupeKey = dedupeKey;
	}

	public static Notification of(NotificationType type, User recipient, MatchApplication application, String title,
			String body) {
		return new Notification(type, recipient, application.getMatch(), application, null, title, body,
				dedupeKey(type, application.getId()));
	}

	public static Notification of(NotificationType type, User recipient, MatchProposal proposal, String title,
			String body) {
		return new Notification(type, recipient, proposal.getMatch(), null, proposal, title, body,
				dedupeKey(type, proposal.getId()));
	}

	public static Notification of(NotificationType type, User recipient, Match match, MatchApplication application,
			String title, String body, String dedupeKey) {
		return new Notification(type, recipient, match, application, null, title, body, dedupeKey);
	}

	public void read(Instant now) {
		if (readAt == null) {
			readAt = now;
		}
	}

	public NotificationCategory getCategory() {
		return isForHost() ? NotificationCategory.HOSTING : NotificationCategory.PARTICIPATING;
	}

	public User getCounterpart() {
		if (!isForHost()) {
			return match.getHost();
		}
		if (application != null) {
			return application.getApplicant();
		}
		return proposal == null ? null : proposal.getRecipient();
	}

	private boolean isForHost() {
		return match.getHost().getId().equals(recipient.getId());
	}

	public static String dedupeKey(NotificationType type, Long sourceId) {
		return type + ":" + sourceId;
	}

	public static String dedupeKey(String occasion, Long matchId, Long recipientId, Instant startsAt) {
		return "%s:%d:%d:%s".formatted(occasion, matchId, recipientId, startsAt);
	}
}
