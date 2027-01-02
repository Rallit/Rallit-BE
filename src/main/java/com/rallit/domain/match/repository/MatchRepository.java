package com.rallit.domain.match.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.user.enums.Gender;
import com.rallit.global.config.TimeConfig;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchRepository extends JpaRepository<Match, Long> {

	String LOCAL_STARTS_AT = "cast(function('timezone', '" + TimeConfig.SERVICE_ZONE_ID
			+ "', s.startsAt) as LocalDateTime)";

	String LOCAL_ENDS_AT = "cast(function('timezone', '" + TimeConfig.SERVICE_ZONE_ID
			+ "', s.endsAt) as LocalDateTime)";

	String LOCAL_START_DATE = "cast(" + LOCAL_STARTS_AT + " as LocalDate)";

	String LOCAL_START_HOUR = "extract(hour from " + LOCAL_STARTS_AT + ")";

	// Keep the final deadline aligned with MatchApplicationEligibility.finalDeadline.
	String RECRUITING_FILTER = """
			where m.status = :matchStatus
			and s.startsAt > timestampadd(hour, 2, :now) and m.recruitmentDeadline > :now
			""";

	String HOSTED_RECRUITING_FILTER = RECRUITING_FILTER + "and m.host.id = :hostId ";

	String HOSTED_STATUS_FILTER = """
			where m.host.id = :hostId and m.status in :statuses and s.startsAt >= :from
			""";

	String MATCH_TYPE_EXISTS = """
			exists (
				select t from Match candidate join candidate.matchTypes t
				where candidate.id = m.id and t in :types
			)
			""";

	String MATCH_TYPE_FILTER = "and (:allTypes = true or " + MATCH_TYPE_EXISTS + ") ";

	// Keep the eligibility predicates aligned with MatchApplicationEligibility.
	String APPLICABLE_CONDITION = """
			m.host.id <> :applicantId
			and (m.sameGenderOnly = false or m.host.gender = :gender)
			and (select count(a) from MatchApplication a
				where a.match.id = m.id and a.applicantGender = :gender
				and a.status in (com.rallit.domain.match.enums.MatchApplicationStatus.PAYMENT_REPORTED,
					com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED))
				< (case when :gender = com.rallit.domain.user.enums.Gender.MALE
					then m.maleRecruitCount else m.femaleRecruitCount end)
			and not exists (
				select a.id from MatchApplication a
				where a.match.id = m.id and a.applicant.id = :applicantId and a.status in :blockingStatuses
			)
			""";

	String APPLICANT_FILTER = "and " + APPLICABLE_CONDITION;

	String SAME_GENDER_PREFERENCE_FILTER = """
			and (:sameGenderOnly = false or m.sameGenderOnly = true)
			""";

	String SAME_GENDER_FILTER = """
			and (:sameGenderOnly = false or (m.sameGenderOnly = true and m.host.gender = :gender))
			""";

	String NTRP_OVERLAP_FILTER = """
			and (m.minNtrp is null or m.minNtrp <= :maximumNtrp)
			and (m.maxNtrp is null or m.maxNtrp >= :minimumNtrp)
			""";

	String NTRP_FIT = """
			(m.minNtrp is not null or m.maxNtrp is not null)
			and (m.minNtrp is null or m.minNtrp <= :ntrp)
			and (m.maxNtrp is null or m.maxNtrp >= :ntrp)
			""";

	String START_ORDER = "s.startsAt, m.id";

	String LIST_ORDER = "order by case when :recommended = true and area.code in :activityAreaCodes then 0 else 1 end, "
			+ "case when :recommended = true and " + NTRP_FIT + " then 0 else 1 end, " + START_ORDER;

	String LIST_FILTER = RECRUITING_FILTER + MATCH_TYPE_FILTER + SAME_GENDER_FILTER + NTRP_OVERLAP_FILTER
			+ "and (:allAreas = true or area.code in :areaCodes) "
			+ "and (:allDates = true or (s.startsAt >= :from and s.startsAt < :before and " + LOCAL_START_DATE
			+ " in :dates)) "
			+ "and cast(" + LOCAL_STARTS_AT + " as LocalTime) >= :startTime "
			+ "and (:anyEndTime = true or " + LOCAL_ENDS_AT
			+ " <= timestampadd(minute, :endMinute, cast(" + LOCAL_START_DATE + " as LocalDateTime))) "
			+ "and (:applicableOnly = false or (" + APPLICABLE_CONDITION + ")) "
			+ "and (:rankedOnly = false or m.ranked = true) ";

	String HOME_RECOMMENDATION_FILTER = RECRUITING_FILTER + MATCH_TYPE_FILTER + APPLICANT_FILTER
			+ SAME_GENDER_PREFERENCE_FILTER + """
			and area.code in :areaCodes
			""" + "and (case when extract(day of week from " + LOCAL_STARTS_AT + ") in (1, 7)"
			+ " then case when " + LOCAL_START_HOUR + " < 12 then 'WEEKEND_MORNING' else 'WEEKEND_AFTERNOON' end"
			+ " else case when " + LOCAL_START_HOUR + " < 12 then 'WEEKDAY_MORNING' else 'WEEKDAY_AFTERNOON' end"
			+ " end) in :timeSlots ";

	String PLAYED_FILTER = """
			and m.status <> com.rallit.domain.match.enums.MatchStatus.CANCELED and s.endsAt <= :now
			""";

	String LATEST_FIRST = "order by s.startsAt desc, m.id desc";

	String FINISHED_FILTER = """
			where s.endsAt > :endedAfter
			and exists (
				select a.id from MatchApplication a
				where a.match.id = m.id and a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED
				and (m.host.id = :userId or a.applicant.id = :userId)
			)
			""" + PLAYED_FILTER;

	String PAST_FILTER = """
			where ((:completed = true and s.endsAt <= :endedBy
				and m.status <> com.rallit.domain.match.enums.MatchStatus.CANCELED
				and ((m.host.id = :userId and exists (
					select a.id from MatchApplication a
					where a.match.id = m.id
					and a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED
				)) or m.id in (
					select a.match.id from MatchApplication a
					where a.applicant.id = :userId
					and a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED
				)))
			or (:canceled = true
				and ((m.host.id = :userId and m.status = com.rallit.domain.match.enums.MatchStatus.CANCELED)
				or (m.id in (
					select a.match.id from MatchApplication a
					where a.applicant.id = :userId and
			""" + MatchApplicationRepository.CANCELED_PARTICIPATION + """
				) and m.id not in (
					select a.match.id from MatchApplication a
					where a.applicant.id = :userId and a.status in :activeStatuses
				)))))
			and (:hostedOnly = false or m.host.id = :userId)
			""";

	@Query(value = """
			select m from Match m
			join fetch m.host
			join fetch m.courtSlot s
			join fetch s.court c
			left join fetch c.area area
			""" + LIST_FILTER + LIST_ORDER, countQuery = """
			select count(m) from Match m join m.courtSlot s join s.court c left join c.area area
			""" + LIST_FILTER)
	Page<Match> findRecruitingMatches(MatchStatus matchStatus, Instant now,
			boolean allTypes, Collection<MatchType> types, boolean allDates, Instant from, Instant before,
			Collection<LocalDate> dates, LocalTime startTime, boolean anyEndTime, long endMinute,
			boolean allAreas, Collection<String> areaCodes, BigDecimal minimumNtrp, BigDecimal maximumNtrp,
			boolean sameGenderOnly, boolean applicableOnly, boolean rankedOnly, Long applicantId, Gender gender,
			Collection<MatchApplicationStatus> blockingStatuses, boolean recommended,
			Collection<String> activityAreaCodes, BigDecimal ntrp, Pageable pageable);

	@Query(value = """
			select m from Match m
			join fetch m.host
			join fetch m.courtSlot s
			join fetch s.court c
			join fetch c.area area
			""" + HOME_RECOMMENDATION_FILTER + "order by case when " + NTRP_FIT + " then 0 else 1 end, " + START_ORDER,
			countQuery = """
			select count(m) from Match m join m.courtSlot s join s.court c join c.area area
			""" + HOME_RECOMMENDATION_FILTER)
	Page<Match> findHomeRecommendations(MatchStatus matchStatus, Instant now,
			boolean allTypes, Collection<MatchType> types, Long applicantId, Gender gender,
			Collection<MatchApplicationStatus> blockingStatuses, boolean sameGenderOnly, Collection<String> areaCodes,
			Collection<String> timeSlots, BigDecimal ntrp, Pageable pageable);

	@Query("""
			select m from Match m
			join fetch m.host
			join fetch m.courtSlot s
			join fetch s.court c
			join fetch c.area
			""" + RECRUITING_FILTER + "and " + MATCH_TYPE_EXISTS + APPLICANT_FILTER + SAME_GENDER_PREFERENCE_FILTER + """
			and s.startsAt >= :from and s.startsAt < :before
			""" + "and " + LOCAL_START_DATE + " in :dates "
			+ "and cast(" + LOCAL_STARTS_AT + " as LocalTime) >= :startTime "
			+ "and " + LOCAL_ENDS_AT + " <= timestampadd(minute, :endMinute, cast(" + LOCAL_START_DATE
			+ " as LocalDateTime)) " + NTRP_OVERLAP_FILTER + "order by " + START_ORDER)
	List<Match> findSearchCandidates(MatchStatus matchStatus, Instant now,
			Instant from, Instant before, Collection<LocalDate> dates, LocalTime startTime, long endMinute,
			Collection<MatchType> types, Long applicantId, Gender gender,
			Collection<MatchApplicationStatus> blockingStatuses, boolean sameGenderOnly,
			BigDecimal minimumNtrp, BigDecimal maximumNtrp);

	@Query("""
			select m from Match m
			join fetch m.courtSlot s
			join fetch s.court c
			left join fetch c.area
			join fetch m.host
			where m.id = :id
			""")
	Optional<Match> findDiscoveryDetail(Long id);

	@Query(value = """
			select m from Match m
			join fetch m.host
			join fetch m.courtSlot s
			join fetch s.court c
			left join fetch c.area
			""" + HOSTED_RECRUITING_FILTER + "order by " + START_ORDER, countQuery = """
			select count(m) from Match m join m.courtSlot s
			""" + HOSTED_RECRUITING_FILTER)
	Page<Match> findRecruitingMatchesByHostId(Long hostId, MatchStatus matchStatus, Instant now, Pageable pageable);

	@Query(value = """
			select m from Match m
			join fetch m.host
			join fetch m.courtSlot s
			join fetch s.court c
			left join fetch c.area
			""" + HOSTED_STATUS_FILTER + "order by " + START_ORDER, countQuery = """
			select count(m) from Match m join m.courtSlot s
			""" + HOSTED_STATUS_FILTER)
	Page<Match> findMatchesByHostIdAndStatuses(Long hostId, Collection<MatchStatus> statuses, Instant from,
			Pageable pageable);

	@Query("select m.host.id from Match m where m.id = :id")
	Optional<Long> findHostIdById(@Param("id") Long id);

	@Query("""
			select m.id from Match m
			join m.courtSlot s
			where m.status = com.rallit.domain.match.enums.MatchStatus.RECRUITING
			and s.startsAt <= timestampadd(hour, 2, :now)
			order by m.id
			""")
	List<Long> findRecruitingIdsPastFinalDeadline(@Param("now") Instant now);

	@Query("""
			select m.id from Match m
			join m.courtSlot s
			where m.status = com.rallit.domain.match.enums.MatchStatus.CONFIRMED
			and s.endsAt <= :now
			order by m.id
			""")
	List<Long> findConfirmedIdsEndedBy(@Param("now") Instant now);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select m from Match m where m.id = :id")
	Optional<Match> findByIdForUpdate(@Param("id") Long id);

	@Lock(LockModeType.PESSIMISTIC_READ)
	@Query("select m from Match m where m.id = :id")
	Optional<Match> findByIdForShare(@Param("id") Long id);

	@Query("""
			select count(m) > 0 from Match m
			join m.courtSlot s
			where m.host.id = :hostId and s.court.id = :courtId and s.courtNumber = :courtNumber
			and s.startsAt < :endsAt and s.endsAt > :startsAt and m.status <> :excludedStatus
			""")
	boolean existsOverlappingHostedMatch(Long hostId, Long courtId, String courtNumber, Instant startsAt,
			Instant endsAt, MatchStatus excludedStatus);

	@Query("""
			select count(m) > 0 from Match m
			join m.courtSlot s
			where m.status in (com.rallit.domain.match.enums.MatchStatus.RECRUITING,
				com.rallit.domain.match.enums.MatchStatus.CONFIRMED) and s.endsAt > :now
			and (m.host.id = :userId or exists (
				select a.id from MatchApplication a
				where a.match.id = m.id and a.applicant.id = :userId and a.status in :applicationStatuses
			))
			""")
	boolean existsOngoingByUserId(Long userId, Collection<MatchApplicationStatus> applicationStatuses, Instant now);

	@Query("""
			select m from Match m
			join fetch m.host
			left join fetch m.matchTypes
			join fetch m.courtSlot s
			join fetch s.court
			where m.id = :id
			""")
	Optional<Match> findDetailById(@Param("id") Long id);

	@Query("""
			select m from Match m
			join fetch m.courtSlot s
			where m.host.id = :hostId
			and exists (
				select a.id from MatchApplication a
				where a.match.id = m.id and a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED
			)
			""" + PLAYED_FILTER + LATEST_FIRST)
	List<Match> findPlayedMatchesByHostId(@Param("hostId") Long hostId, @Param("now") Instant now, Limit limit);

	@Query("""
			select m from MatchApplication a
			join a.match m
			join fetch m.courtSlot s
			where a.applicant.id = :applicantId
			and a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED
			""" + PLAYED_FILTER + LATEST_FIRST)
	List<Match> findPlayedMatchesByApplicantId(@Param("applicantId") Long applicantId, @Param("now") Instant now,
			Limit limit);

	@Query(value = """
			select m from Match m
			join fetch m.host
			join fetch m.courtSlot s
			join fetch s.court c
			left join fetch c.area
			""" + FINISHED_FILTER + "order by s.endsAt, m.id", countQuery = """
			select count(m) from Match m join m.courtSlot s
			""" + FINISHED_FILTER)
	Page<Match> findFinishedMatches(Long userId, Instant endedAfter, Instant now, Pageable pageable);

	@Query(value = """
			select m from Match m
			join fetch m.host
			join fetch m.courtSlot s
			join fetch s.court c
			left join fetch c.area
			""" + PAST_FILTER + LATEST_FIRST, countQuery = """
			select count(m) from Match m join m.courtSlot s
			""" + PAST_FILTER)
	Page<Match> findPastMatches(Long userId, boolean completed, boolean canceled, boolean hostedOnly, Instant endedBy,
			Collection<MatchApplicationStatus> activeStatuses, Pageable pageable);
}
