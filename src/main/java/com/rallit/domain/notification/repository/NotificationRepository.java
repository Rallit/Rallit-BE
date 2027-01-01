package com.rallit.domain.notification.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

import com.rallit.domain.notification.entity.Notification;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	String VISIBLE = """
			where n.recipient.id = :recipientId
				and n.createdAt >= :from
				and (:unreadOnly = false or n.readAt is null)
				and case when m.host.id = :recipientId then 'HOSTING' else 'PARTICIPATING' end in :categories
				and not (n.type = com.rallit.domain.notification.enums.NotificationType.PROPOSAL_RECEIVED
					and (p.status = com.rallit.domain.match.enums.MatchProposalStatus.EXPIRED
						or p.status = com.rallit.domain.match.enums.MatchProposalStatus.PENDING and p.replyDueAt <= :now))
			""";

	@Query(value = """
			select n from Notification n
				join fetch n.match m
				join fetch m.host
				left join fetch n.application a
				left join fetch a.applicant
				left join fetch n.proposal p
				left join fetch p.recipient
			""" + VISIBLE + "order by n.createdAt desc, n.id desc",
			countQuery = "select count(n) from Notification n join n.match m left join n.proposal p " + VISIBLE)
	Page<Notification> findVisible(Long recipientId, Instant from, Instant now, boolean unreadOnly,
			Collection<String> categories, Pageable pageable);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select n from Notification n where n.id = :id and n.recipient.id = :recipientId")
	Optional<Notification> findByIdAndRecipientIdForUpdate(Long id, Long recipientId);

	@Query("select n.id from Notification n where n.dedupeKey = :dedupeKey")
	Long findIdByDedupeKey(String dedupeKey);

	@NativeQuery("select dedupe_key from notification where dedupe_key = any(:dedupeKeys)")
	Set<String> findSavedDedupeKeys(String[] dedupeKeys);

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
