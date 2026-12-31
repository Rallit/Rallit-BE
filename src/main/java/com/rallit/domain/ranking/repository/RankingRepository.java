package com.rallit.domain.ranking.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import com.rallit.domain.match.entity.MatchResult;
import com.rallit.domain.ranking.model.PlayerOutcome;
import com.rallit.domain.ranking.model.PlayerScore;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface RankingRepository extends Repository<MatchResult, Long> {

	@Query("""
			select new com.rallit.domain.ranking.model.PlayerScore(
				u.id,
				sum(p.points),
				count(case when p.outcome = com.rallit.domain.match.enums.MatchOutcome.WIN then 1 end),
				count(case when p.outcome = com.rallit.domain.match.enums.MatchOutcome.DRAW then 1 end),
				count(case when p.outcome in (com.rallit.domain.match.enums.MatchOutcome.LOSS,
					com.rallit.domain.match.enums.MatchOutcome.FORFEIT) then 1 end),
				count(case when p.outcome <> com.rallit.domain.match.enums.MatchOutcome.NO_SHOW then 1 end),
				max(r.confirmedAt))
			from MatchResult r
			join r.players p
			join User u on u.id = key(p)
			where r.confirmedAt >= :from and r.confirmedAt < :until
			and p.points is not null
			and u.status = com.rallit.domain.user.enums.UserStatus.ACTIVE
			group by u.id
			""")
	List<PlayerScore> sumScores(Instant from, Instant until);

	@Query("""
			select new com.rallit.domain.ranking.model.PlayerOutcome(key(p), p.outcome)
			from MatchResult r
			join r.players p
			where key(p) in :userIds
			and r.confirmedAt >= :from and r.confirmedAt < :until
			and p.points is not null
			and p.outcome not in (com.rallit.domain.match.enums.MatchOutcome.ATTENDED,
				com.rallit.domain.match.enums.MatchOutcome.NO_SHOW)
			order by r.confirmedAt desc, r.id desc
			""")
	List<PlayerOutcome> findLatestOutcomes(Collection<Long> userIds, Instant from, Instant until);
}
