package com.rallit.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import com.rallit.domain.match.service.MatchApplicationExpiry;
import com.rallit.domain.match.service.MatchApplicationExpiryJob;
import com.rallit.domain.match.service.MatchFinalDeadlineFollowUp;
import com.rallit.domain.match.service.MatchFinalDeadlineFollowUpJob;
import com.rallit.domain.match.service.MatchResultConfirmation;
import com.rallit.domain.match.service.MatchResultConfirmationJob;
import com.rallit.domain.notification.client.WebPushClient;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.entity.PushSubscription;
import com.rallit.domain.notification.event.NotificationSaved;
import com.rallit.domain.notification.repository.NotificationRepository;
import com.rallit.domain.notification.repository.PushSubscriptionRepository;
import com.rallit.domain.notification.service.PushNotificationListener;
import com.rallit.domain.notification.service.ScheduledNotificationJob;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import tools.jackson.databind.ObjectMapper;

class SchedulingConfigTest {

	private final List<String> threads = new CopyOnWriteArrayList<>();
	private final ApplicationContextRunner contexts = new ApplicationContextRunner()
			.withInitializer(new ConfigDataApplicationContextInitializer())
			.withPropertyValues("RALLIT_ENV_FILE=.env.test-disabled")
			.withConfiguration(AutoConfigurations.of(TaskExecutionAutoConfiguration.class,
					TaskSchedulingAutoConfiguration.class))
			.withUserConfiguration(AsyncConfig.class, SchedulingConfig.class);

	@Test
	void runsScheduledWorkOnTwoThreadsOfItsOwn() {
		contexts.withBean(Tick.class, threads).run(context -> {
			await().untilAsserted(() -> assertThat(threads).isNotEmpty()
					.allSatisfy(name -> assertThat(name).startsWith("scheduling-")));
			assertThat(context.getBean(ThreadPoolTaskScheduler.class).getScheduledThreadPoolExecutor().getCorePoolSize())
					.isEqualTo(2);
		});
	}

	@Test
	void keepsWebPushOnTheAsyncThreadsNextToTheScheduler() {
		var notifications = mock(NotificationRepository.class);
		var subscriptions = mock(PushSubscriptionRepository.class);
		var client = mock(WebPushClient.class);
		when(client.isEnabled()).thenAnswer(call -> threads.add(Thread.currentThread().getName()));
		when(client.send(any(), any(), any(), any())).thenAnswer(call -> {
			threads.add(Thread.currentThread().getName());
			return WebPushClient.Result.SENT;
		});
		when(notifications.findById(1L)).thenReturn(Optional.of(mock(Notification.class, Answers.RETURNS_DEEP_STUBS)));
		when(subscriptions.findAllByUserIdOrderById(any())).thenReturn(List.of(mock(PushSubscription.class)));

		contexts.withBean(NotificationRepository.class, () -> notifications)
				.withBean(PushSubscriptionRepository.class, () -> subscriptions)
				.withBean(WebPushClient.class, () -> client)
				.withBean(ObjectMapper.class)
				.withBean(PushNotificationListener.class)
				.run(context -> {
					assertThat(context).hasSingleBean(ThreadPoolTaskScheduler.class);

					context.getBean(PushNotificationListener.class).on(new NotificationSaved(1L, null));

					await().untilAsserted(() -> assertThat(threads).hasSize(2)
							.allSatisfy(name -> assertThat(name).startsWith("async-")));
				});
	}

	@Test
	void looksForDueNotificationsEveryMinute() {
		contexts.withBean(NotificationRepository.class, () -> mock(NotificationRepository.class))
				.withBean(ScheduledNotificationJob.class)
				.run(context -> assertThat(context.getBean(ScheduledTaskHolder.class).getScheduledTasks()).singleElement()
						.extracting(ScheduledTask::getTask).isInstanceOfSatisfying(CronTask.class,
								task -> assertThat(task.getExpression()).isEqualTo("0 * * * * *")));
	}

	@Test
	void looksForOverdueApplicationsEveryMinute() {
		contexts.withBean(MatchApplicationExpiry.class, () -> mock(MatchApplicationExpiry.class))
				.withBean(MatchApplicationExpiryJob.class)
				.run(context -> assertThat(context.getBean(ScheduledTaskHolder.class).getScheduledTasks()).singleElement()
						.extracting(ScheduledTask::getTask).isInstanceOfSatisfying(CronTask.class,
								task -> assertThat(task.getExpression()).isEqualTo("0 * * * * *")));
	}

	@Test
	void looksForMatchesPastTheFinalDeadlineEveryMinute() {
		contexts.withBean(MatchFinalDeadlineFollowUp.class, () -> mock(MatchFinalDeadlineFollowUp.class))
				.withBean(MatchFinalDeadlineFollowUpJob.class)
				.run(context -> assertThat(context.getBean(ScheduledTaskHolder.class).getScheduledTasks()).singleElement()
						.extracting(ScheduledTask::getTask).isInstanceOfSatisfying(CronTask.class,
								task -> assertThat(task.getExpression()).isEqualTo("0 * * * * *")));
	}

	@Test
	void looksForResultsToConfirmEveryMinute() {
		contexts.withBean(MatchResultConfirmation.class, () -> mock(MatchResultConfirmation.class))
				.withBean(MatchResultConfirmationJob.class)
				.run(context -> assertThat(context.getBean(ScheduledTaskHolder.class).getScheduledTasks()).singleElement()
						.extracting(ScheduledTask::getTask).isInstanceOfSatisfying(CronTask.class,
								task -> assertThat(task.getExpression()).isEqualTo("0 * * * * *")));
	}

	@Test
	void canBeTurnedOff() {
		contexts.withPropertyValues("rallit.scheduling.enabled=false").withBean(Tick.class, threads)
				.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(ScheduledTaskHolder.class));
	}

	static class Tick {

		private final List<String> threads;

		Tick(List<String> threads) {
			this.threads = threads;
		}

		@Scheduled(fixedDelay = 10)
		void run() {
			threads.add(Thread.currentThread().getName());
		}
	}
}
