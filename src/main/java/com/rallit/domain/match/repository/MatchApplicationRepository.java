package com.rallit.domain.match.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.user.enums.Gender;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchApplicationRepository extends JpaRepository<MatchApplication, Long> {

	String CANCELED_PARTICIPATION = """
			a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CANCELED
			and (a.paymentConfirmedAt is not null or (a.paymentReportedAt is not null
				and a.cancelReason = com.rallit.domain.match.enums.MatchApplicationCancelReason.MATCH_CANCELED))
			""";

	long countByMatchIdAndApplicantGenderAndStatusIn(Long matchId, Gender applicantGender,
			Collection<MatchApplicationStatus> statuses);

	boolean existsByMatchIdAndStatusIn(Long matchId, Collection<MatchApplicationStatus> statuses);

	@Query("""
			select count(a) > 0 from MatchApplication a
			where a.match.id = :matchId and a.applicant.id = :applicantId
			and (a.status = com.rallit.domain.match.enums.MatchApplicationStatus.EXPIRED
				or a.cancelReason = com.rallit.domain.match.enums.MatchApplicationCancelReason.MATCH_CANCELED)
			""")
	boolean existsExpiredOrClosedByMatchCancellation(Long matchId, Long applicantId);

	@Query("""
			select a.status from MatchApplication a
			where a.match.id = :matchId and a.applicant.id = :applicantId and a.status in :statuses
			""")
	List<MatchApplicationStatus> findStatusesByMatchIdAndApplicantIdAndStatusIn(@Param("matchId") Long matchId,
			@Param("applicantId") Long applicantId, @Param("statuses") Collection<MatchApplicationStatus> statuses);

	@Query(value = """
			select a from MatchApplication a
			join fetch a.match m
			join fetch m.courtSlot s
			join fetch s.court c
			left join fetch c.area
			where a.applicant.id = :applicantId and a.status in :statuses
			and s.startsAt >= :from and (cast(:to as Instant) is null or s.startsAt < :to)
			order by s.startsAt, a.id
			""", countQuery = """
			select count(a) from MatchApplication a
			join a.match m
			join m.courtSlot s
			where a.applicant.id = :applicantId and a.status in :statuses
			and s.startsAt >= :from and (cast(:to as Instant) is null or s.startsAt < :to)
			""")
	Page<MatchApplication> findScheduledByApplicantId(@Param("applicantId") Long applicantId,
			@Param("statuses") Collection<MatchApplicationStatus> statuses, @Param("from") Instant from,
			@Param("to") Instant to, Pageable pageable);

	@Query(value = """
			select a from MatchApplication a
			join fetch a.match m
			join fetch m.courtSlot s
			join fetch s.court c
			left join fetch c.area
			where a.applicant.id = :applicantId and a.status in :statuses and a.closedAt >= :closedFrom
			order by a.closedAt desc, a.id desc
			""", countQuery = """
			select count(a) from MatchApplication a
			where a.applicant.id = :applicantId and a.status in :statuses and a.closedAt >= :closedFrom
			""")
	Page<MatchApplication> findClosedByApplicantId(@Param("applicantId") Long applicantId,
			@Param("statuses") Collection<MatchApplicationStatus> statuses, @Param("closedFrom") Instant closedFrom,
			Pageable pageable);

	@Query("""
			select a.match.id as matchId, count(a) as count from MatchApplication a
			where a.match.id in :matchIds and a.status in :statuses
			group by a.match.id
			""")
	List<MatchApplicationCount> countByMatchIdsAndStatuses(@Param("matchIds") Collection<Long> matchIds,
			@Param("statuses") Collection<MatchApplicationStatus> statuses);

	@Query("""
			select a.match.id as matchId, count(a) as count from MatchApplication a
			where a.match.id in :matchIds and a.applicantGender = :gender and a.status in :statuses
			group by a.match.id
			""")
	List<MatchApplicationCount> countByMatchIdsAndApplicantGenderAndStatuses(
			@Param("matchIds") Collection<Long> matchIds, @Param("gender") Gender gender,
			@Param("statuses") Collection<MatchApplicationStatus> statuses);

	@Query("""
			select a.match.id from MatchApplication a
			where a.match.id in :matchIds and a.applicant.id = :applicantId and a.status in :statuses
			""")
	Set<Long> findMatchIdsByApplicantIdAndStatuses(@Param("matchIds") Collection<Long> matchIds,
			@Param("applicantId") Long applicantId, @Param("statuses") Collection<MatchApplicationStatus> statuses);

	@Query("""
			select a from MatchApplication a
			join fetch a.match m
			join fetch m.host
			left join fetch m.matchTypes
			join fetch m.courtSlot s
			join fetch s.court
			where a.id = :id and a.applicant.id = :applicantId
			""")
	Optional<MatchApplication> findDetailByIdAndApplicantId(@Param("id") Long id,
			@Param("applicantId") Long applicantId);

	@Query("select a.match.id from MatchApplication a where a.id = :id")
	Optional<Long> findMatchIdById(@Param("id") Long id);

	@Query("select a.match.id from MatchApplication a where a.id = :id and a.applicant.id = :applicantId")
	Optional<Long> findMatchIdByIdAndApplicantId(@Param("id") Long id, @Param("applicantId") Long applicantId);

	@Query(value = """
			select a from MatchApplication a
			join fetch a.applicant
			join fetch a.match m
			join fetch m.courtSlot s
			join fetch s.court
			where a.status in :statuses
			order by case when a.status = com.rallit.domain.match.enums.MatchApplicationStatus.PAYMENT_REPORTED
				then 0 else 1 end, a.paymentReportedAt, a.paymentDueAt, a.id
			""", countQuery = "select count(a) from MatchApplication a where a.status in :statuses")
	Page<MatchApplication> findAwaitingPayment(@Param("statuses") Collection<MatchApplicationStatus> statuses,
			Pageable pageable);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from MatchApplication a where a.id = :id and a.applicant.id = :applicantId")
	Optional<MatchApplication> findByIdAndApplicantIdForUpdate(@Param("id") Long id,
			@Param("applicantId") Long applicantId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from MatchApplication a where a.id = :id and a.match.id = :matchId")
	Optional<MatchApplication> findByIdAndMatchIdForUpdate(@Param("id") Long id, @Param("matchId") Long matchId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select a from MatchApplication a
			where a.match.id = :matchId and a.applicant.id = :applicantId and a.status in :statuses
			order by a.id
			""")
	List<MatchApplication> findAllByMatchIdAndApplicantIdAndStatusInForUpdate(@Param("matchId") Long matchId,
			@Param("applicantId") Long applicantId, @Param("statuses") Collection<MatchApplicationStatus> statuses);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select a from MatchApplication a
			where a.applicant.id = :applicantId
			and a.status = com.rallit.domain.match.enums.MatchApplicationStatus.PENDING and a.acceptDueAt > :now
			and a.match.id in (
				select m.id from Match m
				where m.courtSlot.startsAt < :endsAt and m.courtSlot.endsAt > :startsAt
			)
			order by a.id
			""")
	List<MatchApplication> findPendingOverlappingForUpdate(@Param("applicantId") Long applicantId,
			@Param("startsAt") Instant startsAt, @Param("endsAt") Instant endsAt, @Param("now") Instant now);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from MatchApplication a where a.match.id = :matchId and a.status in :statuses order by a.id")
	List<MatchApplication> findAllByMatchIdAndStatusInForUpdate(@Param("matchId") Long matchId,
			@Param("statuses") Collection<MatchApplicationStatus> statuses);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select a from MatchApplication a
			where a.match.id = :matchId and a.applicantGender = :gender and a.status in :statuses
			order by a.id
			""")
	List<MatchApplication> findAllByMatchIdAndApplicantGenderAndStatusInForUpdate(@Param("matchId") Long matchId,
			@Param("gender") Gender gender, @Param("statuses") Collection<MatchApplicationStatus> statuses);

	@Query("""
			select a from MatchApplication a
			join fetch a.applicant
			where a.match.id = :matchId and a.status in :statuses
			order by a.id
			""")
	List<MatchApplication> findAllWithApplicantByMatchIdAndStatusIn(@Param("matchId") Long matchId,
			@Param("statuses") Collection<MatchApplicationStatus> statuses);

	@Query("""
			select a.match.id as matchId, a.applicant.id as userId from MatchApplication a
			where a.match.id in :matchIds and a.status = :status
			order by a.applicant.id
			""")
	List<MatchApplicant> findApplicantsByMatchIdsAndStatus(@Param("matchIds") Collection<Long> matchIds,
			@Param("status") MatchApplicationStatus status);

	@Query("""
			select a from MatchApplication a
			where a.match.id in :matchIds and a.applicant.id = :applicantId
			and (a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED or (
			""" + CANCELED_PARTICIPATION + ")) order by a.id")
	List<MatchApplication> findPastParticipations(@Param("matchIds") Collection<Long> matchIds,
			@Param("applicantId") Long applicantId);

	@Query("""
			select a from MatchApplication a
			join fetch a.applicant
			where a.match.id in :matchIds and a.status in :statuses
			order by a.id
			""")
	List<MatchApplication> findAllWithApplicantByMatchIdsAndStatuses(@Param("matchIds") Collection<Long> matchIds,
			@Param("statuses") Collection<MatchApplicationStatus> statuses);

	@Query("""
			select a.id as applicationId, a.match.id as matchId
			from MatchApplication a
			join a.match m
			join m.courtSlot s
			where (a.status = com.rallit.domain.match.enums.MatchApplicationStatus.PENDING and a.acceptDueAt <= :now)
			or (a.status = com.rallit.domain.match.enums.MatchApplicationStatus.PAYMENT_PENDING
				and a.paymentDueAt <= :now)
			or (a.status = com.rallit.domain.match.enums.MatchApplicationStatus.PAYMENT_REPORTED
				and s.startsAt <= :now)
			order by a.id
			""")
	List<OverdueApplication> findOverdue(@Param("now") Instant now);

	interface OverdueApplication {

		Long getApplicationId();

		Long getMatchId();
	}

	interface MatchApplicant {

		Long getMatchId();

		Long getUserId();
	}

	interface MatchApplicationCount {

		Long getMatchId();

		long getCount();
	}
}
