package com.rallit.domain.notification.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.notification.entity.Notification;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface ScheduledNotificationRepository extends Repository<Notification, Long> {

	@Query("""
			select m.id as matchId, m.host.id as hostId, a.applicant.id as applicantId, a.acceptedAt as acceptedAt,
				s.startsAt as startsAt
			from MatchApplication a
			join a.match m
			join m.courtSlot s
			where a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED
			and m.status in :matchStatuses and s.startsAt > :now and s.startsAt < :until
			order by s.startsAt, m.id
			""")
	List<UpcomingParticipant> findUpcomingParticipants(Collection<MatchStatus> matchStatuses, Instant now, Instant until);

	interface UpcomingParticipant {

		Long getMatchId();

		Long getHostId();

		Long getApplicantId();

		Instant getAcceptedAt();

		Instant getStartsAt();
	}
}
