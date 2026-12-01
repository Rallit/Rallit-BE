package com.rallit.domain.court.repository;

import java.util.Optional;

import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.court.enums.EvidenceReviewStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourtSlotRepository extends JpaRepository<CourtSlot, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from CourtSlot s where s.id = :id")
	Optional<CourtSlot> findByIdForUpdate(@Param("id") Long id);

	@Query(value = """
			select s as slot, m.id as matchId from CourtSlot s
			join fetch s.court
			join fetch s.registrant
			left join Match m on m.courtSlot = s
			where s.evidenceReviewStatus = :status
			order by s.createdAt, s.id
			""", countQuery = "select count(s) from CourtSlot s where s.evidenceReviewStatus = :status")
	Page<EvidenceReviewTarget> findAllByEvidenceReviewStatus(@Param("status") EvidenceReviewStatus status,
			Pageable pageable);

	interface EvidenceReviewTarget {

		CourtSlot getSlot();

		Long getMatchId();
	}
}
