package com.rallit.domain.match.repository;

import java.util.Optional;
import java.util.Set;

import com.rallit.domain.match.entity.MatchAttendance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MatchAttendanceRepository extends JpaRepository<MatchAttendance, Long> {

	@Query("select a.user.id from MatchAttendance a where a.match.id = :matchId")
	Set<Long> findUserIdsByMatchId(Long matchId);

	Optional<MatchAttendance> findByMatchIdAndUserId(Long matchId, Long userId);
}
