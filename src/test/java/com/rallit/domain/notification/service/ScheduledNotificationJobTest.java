package com.rallit.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.notification.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class ScheduledNotificationJobTest {

	private final ScheduledNotification reminder = mock();
	private final ScheduledNotification expiry = mock();
	private final NotificationRepository notifications = mock();
	private final ScheduledNotificationJob job = new ScheduledNotificationJob(List.of(reminder, expiry), notifications);

	@BeforeEach
	void setUp() {
		when(reminder.type()).thenReturn(NotificationType.MATCH_REMINDER);
		when(expiry.type()).thenReturn(NotificationType.PROPOSAL_REJECTED);
	}

	@Test
	void opensOnlyTheMatchesWithSomethingLeftToSend() {
		when(reminder.findDueMatchIdsByDedupeKey()).thenReturn(Map.of("1:host", 1L, "1:guest", 1L, "2:host", 2L,
				"3:host", 3L, "3:guest", 3L));
		when(notifications.findSavedDedupeKeys(anyCollection())).thenReturn(Set.of("1:host", "1:guest", "3:host"));

		job.run();

		verify(reminder, never()).send(1L);
		verify(reminder).send(2L);
		verify(reminder).send(3L);
	}

	@Test
	void asksForNothingWhenNothingIsDue() {
		job.run();

		verifyNoInteractions(notifications);
		verify(reminder, never()).send(any());
	}

	@Test
	void sendsTheRestWhenOneMatchFails(CapturedOutput output) {
		when(reminder.findDueMatchIdsByDedupeKey()).thenReturn(Map.of("1", 1L, "2", 2L));
		when(expiry.findDueMatchIdsByDedupeKey()).thenReturn(Map.of("3", 3L));
		doThrow(new IllegalStateException("저장 실패")).when(reminder).send(1L);

		job.run();

		verify(reminder).send(2L);
		verify(expiry).send(3L);
		assertThat(output).contains("Scheduled notification failed: type=MATCH_REMINDER, matchId=1");
	}

	@Test
	void runsTheOtherKindsWhenOneLookupFails(CapturedOutput output) {
		when(reminder.findDueMatchIdsByDedupeKey()).thenThrow(new IllegalStateException("조회 실패"));
		when(expiry.findDueMatchIdsByDedupeKey()).thenReturn(Map.of("3", 3L));

		job.run();

		verify(expiry).send(3L);
		assertThat(output).contains("Scheduled notification lookup failed: type=MATCH_REMINDER");
	}
}
