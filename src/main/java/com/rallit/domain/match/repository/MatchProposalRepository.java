package com.rallit.domain.match.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchProposalStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface MatchProposalRepository extends JpaRepository<MatchProposal, Long> {

	boolean existsByMatchIdAndRecipientId(Long matchId, Long recipientId);

	boolean existsByMatchIdAndStatusInAndReplyDueAtAfter(Long matchId, Collection<MatchProposalStatus> statuses,
			Instant now);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select p from MatchProposal p
			where p.match.id = :matchId and p.recipient.id = :recipientId
			and p.status <> com.rallit.domain.match.enums.MatchProposalStatus.EXPIRED
			""")
	Optional<MatchProposal> findUnexpiredForUpdate(Long matchId, Long recipientId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from MatchProposal p where p.match.id = :matchId and p.status = :status order by p.id")
	List<MatchProposal> findAllByMatchIdAndStatusForUpdate(Long matchId, MatchProposalStatus status);
}
