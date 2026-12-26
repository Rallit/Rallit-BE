package com.rallit.domain.notification.repository;

import java.time.Instant;
import java.util.List;

import com.rallit.domain.notification.entity.PushSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {

	List<PushSubscription> findAllByUserIdOrderById(Long userId);

	boolean existsByIdAndUserId(Long id, Long userId);

	@Query("select s.id from PushSubscription s where s.endpoint = :endpoint")
	Long findIdByEndpoint(String endpoint);

	@Modifying
	@Query("""
			insert into PushSubscription (user, endpoint, p256dh, auth, createdAt, updatedAt)
			values (:#{#subscription.user}, :#{#subscription.endpoint}, :#{#subscription.p256dh},
				:#{#subscription.auth}, :now, :now)
			on conflict (endpoint) do update
				set user = excluded.user, p256dh = excluded.p256dh, auth = excluded.auth, updatedAt = excluded.updatedAt
			""")
	void register(PushSubscription subscription, Instant now);

	@Modifying
	@Query("""
			delete from PushSubscription s
			where s.user.id = :userId and s.id not in (
				select recent.id from PushSubscription recent where recent.user.id = :userId
				order by recent.updatedAt desc, recent.id desc limit :limit)
			""")
	void deleteAllButRecent(Long userId, int limit);

	@Transactional
	@Modifying
	@Query("delete from PushSubscription s where s.id = :id and s.user.id = :userId")
	void deleteByIdAndUserId(Long id, Long userId);
}
