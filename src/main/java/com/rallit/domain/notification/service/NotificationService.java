package com.rallit.domain.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

import com.rallit.domain.notification.dto.NotificationResponse;
import com.rallit.domain.notification.enums.NotificationCategory;
import com.rallit.domain.notification.exception.NotificationErrorStatus;
import com.rallit.domain.notification.repository.NotificationRepository;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.TimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationService {

	private static final int VISIBLE_DAYS = 30;

	private final NotificationRepository notifications;
	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<NotificationResponse> list(Long userId, NotificationCategory category, boolean unreadOnly,
			int page, int size) {
		Instant now = clock.instant();
		return PageResponse.from(notifications.findVisible(userId, visibleFrom(now), now, unreadOnly, namesOf(category),
				PageRequest.of(page, size)).map(NotificationResponse::from));
	}

	@Transactional
	public void read(Long userId, Long notificationId) {
		notifications.findByIdAndRecipientIdForUpdate(notificationId, userId)
				.orElseThrow(() -> new GeneralException(NotificationErrorStatus.NOTIFICATION_NOT_FOUND))
				.read(clock.instant().truncatedTo(ChronoUnit.MICROS));
	}

	private static Instant visibleFrom(Instant now) {
		return LocalDate.ofInstant(now, TimeConfig.SERVICE_ZONE).minusDays(VISIBLE_DAYS)
				.atStartOfDay(TimeConfig.SERVICE_ZONE).toInstant();
	}

	private static List<String> namesOf(NotificationCategory category) {
		return category == null
				? Arrays.stream(NotificationCategory.values()).map(Enum::name).toList()
				: List.of(category.name());
	}
}
