package com.rallit.domain.notification.repository;

import java.time.Instant;

import com.rallit.domain.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	@Modifying
	@Query("""
			insert into Notification (recipient, match, application, proposal, type, title, body, dedupeKey,
				createdAt, updatedAt)
			values (:#{#notification.recipient}, :#{#notification.match}, :#{#notification.application},
				:#{#notification.proposal}, :#{#notification.type}, :#{#notification.title}, :#{#notification.body},
				:#{#notification.dedupeKey}, :now, :now)
			on conflict (dedupeKey) do nothing
			""")
	int saveIfAbsent(Notification notification, Instant now);

	@Modifying
	@Query("delete from Notification n where n.dedupeKey = :dedupeKey")
	int deleteByDedupeKey(String dedupeKey);
}
