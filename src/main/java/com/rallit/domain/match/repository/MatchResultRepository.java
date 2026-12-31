package com.rallit.domain.match.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.rallit.domain.match.entity.MatchResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MatchResultRepository extends JpaRepository<MatchResult, Long> {

	Optional<MatchResult> findByMatchId(Long matchId);

	@Query("""
			select m.id from Match m
			join m.courtSlot s
			where s.endsAt <= :endedBy and m.status <> com.rallit.domain.match.enums.MatchStatus.CANCELED
			and exists (
				select a.id from MatchApplication a
				where a.match.id = m.id and a.status = com.rallit.domain.match.enums.MatchApplicationStatus.CONFIRMED
			)
			and not exists (select r.id from MatchResult r where r.match.id = m.id)
			order by s.endsAt, m.id
			""")
	List<Long> findUnconfirmedMatchIds(Instant endedBy);

	@Query("""
			select sum(case when myOutcome = com.rallit.domain.match.enums.MatchGameOutcome.WIN then 1 else -1 end)
			from MatchResult r
			join r.players me
			join r.players rival
			join MatchGame g on g.match = r.match
			join g.players myOutcome
			join g.players rivalOutcome
			where key(me) = :userId and key(rival) = :rivalId
			and key(myOutcome) = :userId and key(rivalOutcome) = :rivalId
			and myOutcome <> rivalOutcome
			and com.rallit.domain.match.enums.MatchGameOutcome.WIN in (myOutcome, rivalOutcome)
			group by r.id
			""")
	List<Long> findGameDifferences(Long userId, Long rivalId);
}
