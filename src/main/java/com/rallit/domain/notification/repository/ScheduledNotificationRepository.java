package com.rallit.domain.notification.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.notification.entity.Notification;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface ScheduledNotificationRepository extends Repository<Notification, Long> {

	@Query("""
			select m.id as matchId, m.host.id as hostId, a.applicant.id as applicantId,
				a.paymentConfirmedAt as confirmedAt,
				s.startsAt as startsAt
			from MatchApplication a
			join a.match m
			join m.courtSlot s
			where a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED
			and m.status in :matchStatuses and s.startsAt > :now and s.startsAt < :until
			order by s.startsAt, m.id
			""")
	List<UpcomingParticipant> findUpcomingParticipants(Collection<MatchStatus> matchStatuses, Instant now, Instant until);

	@Query("""
			select p.id as proposalId, m.id as matchId
			from MatchProposal p
			join p.match m
			join m.courtSlot s
			where p.status = com.rallit.domain.match.enums.MatchProposalStatus.PENDING
			and p.replyDueAt <= :now and s.startsAt > :now
			order by p.replyDueAt, p.id
			""")
	List<OverdueProposal> findOverdueProposals(Instant now);

	@Query("""
			select a.id as applicationId, a.match.id as matchId, a.acceptedAt as acceptedAt,
				a.paymentDueAt as paymentDueAt
			from MatchApplication a
			where a.status = com.rallit.domain.match.enums.MatchApplicationStatus.PAYMENT_PENDING
			and a.paymentDueAt > :now and a.paymentDueAt <= :until
			order by a.paymentDueAt, a.id
			""")
	List<PaymentDue> findPaymentsDueBetween(Instant now, Instant until);

	@Query("""
			select m.id as matchId, m.host.id as hostId, m.createdAt as openedAt, s.startsAt as startsAt
			from Match m
			join m.courtSlot s
			where m.status = com.rallit.domain.match.enums.MatchStatus.RECRUITING
			and s.startsAt > :now and s.startsAt <= :until
			and (m.maleRecruitCount > (
					select count(a) from MatchApplication a
					where a.match.id = m.id and a.status in :occupying
					and a.applicantGender = com.rallit.domain.user.enums.Gender.MALE)
				or m.femaleRecruitCount > (
					select count(a) from MatchApplication a
					where a.match.id = m.id and a.status in :occupying
					and a.applicantGender = com.rallit.domain.user.enums.Gender.FEMALE))
			order by s.startsAt, m.id
			""")
	List<UnfilledMatch> findUnfilledMatches(Collection<MatchApplicationStatus> occupying, Instant now, Instant until);

	@Query("""
			select m.id as matchId, m.host.id as hostId, s.startsAt as startsAt
			from Match m
			join m.courtSlot s
			where m.status <> com.rallit.domain.match.enums.MatchStatus.CANCELED
			and s.endsAt > :endedAfter and s.endsAt <= :endedBy
			and exists (
				select a.id from MatchApplication a
				where a.match.id = m.id
				and a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED)
			and not exists (select g.id from MatchGame g where g.match.id = m.id)
			order by s.endsAt, m.id
			""")
	List<UnrecordedMatch> findUnrecordedMatches(Instant endedAfter, Instant endedBy);

	interface UpcomingParticipant {

		Long getMatchId();

		Long getHostId();

		Long getApplicantId();

		Instant getConfirmedAt();

		Instant getStartsAt();
	}

	interface OverdueProposal {

		Long getProposalId();

		Long getMatchId();
	}

	interface PaymentDue {

		Long getApplicationId();

		Long getMatchId();

		Instant getAcceptedAt();

		Instant getPaymentDueAt();
	}

	interface UnrecordedMatch {

		Long getMatchId();

		Long getHostId();

		Instant getStartsAt();
	}

	interface UnfilledMatch {

		Long getMatchId();

		Long getHostId();

		Instant getOpenedAt();

		Instant getStartsAt();
	}
}
