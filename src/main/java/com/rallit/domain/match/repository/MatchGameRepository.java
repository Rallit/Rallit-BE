package com.rallit.domain.match.repository;

import java.util.List;
import java.util.Optional;

import com.rallit.domain.match.entity.MatchGame;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MatchGameRepository extends JpaRepository<MatchGame, Long> {

	@Query("select g from MatchGame g join fetch g.players where g.match.id = :matchId order by g.id")
	List<MatchGame> findAllByMatchId(Long matchId);

	Optional<MatchGame> findByIdAndMatchId(Long id, Long matchId);

	boolean existsByMatchId(Long matchId);
}
