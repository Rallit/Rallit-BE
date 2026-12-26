package com.rallit.domain.notification.dto;

import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;

public record PushMessage(Long notificationId, NotificationType type, String title, String body, Long matchId,
		Long applicationId, Long proposalId) {

	public static PushMessage from(Notification notification) {
		var application = notification.getApplication();
		var proposal = notification.getProposal();
		return new PushMessage(notification.getId(), notification.getType(), notification.getTitle(),
				notification.getBody(), notification.getMatch().getId(),
				application == null ? null : application.getId(), proposal == null ? null : proposal.getId());
	}
}
