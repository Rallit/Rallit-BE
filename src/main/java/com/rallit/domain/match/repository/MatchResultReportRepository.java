package com.rallit.domain.match.repository;

import java.util.Set;

import com.rallit.domain.match.entity.MatchResultReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MatchResultReportRepository extends JpaRepository<MatchResultReport, Long> {

	@Query("select r.reporter.id from MatchResultReport r where r.match.id = :matchId")
	Set<Long> findReporterIdsByMatchId(Long matchId);
}
