package com.rallit.domain.match.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchProposalStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface MatchProposalRepository extends JpaRepository<MatchProposal, Long> {

	String WAITING = "p.status = com.rallit.domain.match.enums.MatchProposalStatus.PENDING and p.replyDueAt > :now";

	String CLOSED_AT = "coalesce(p.respondedAt, p.replyDueAt)";

	String FETCH_MATCH = """
			join fetch p.match m
			join fetch m.host
			join fetch m.courtSlot s
			join fetch s.court c
			left join fetch c.area
			""";

	String SENT_FILTER = "where m.host.id = :hostId and (" + CLOSED_AT + " > :closedAfter "
			+ "or p.status = com.rallit.domain.match.enums.MatchProposalStatus.ACCEPTED) ";

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select p from MatchProposal p
			where p.match.id = :matchId and p.recipient.id = :recipientId
			and p.status <> com.rallit.domain.match.enums.MatchProposalStatus.EXPIRED
			""")
	Optional<MatchProposal> findUnexpiredForUpdate(Long matchId, Long recipientId);

	@Query("""
			select p from MatchProposal p
			where p.match.id in :matchIds and p.recipient.id = :recipientId
			and p.status <> com.rallit.domain.match.enums.MatchProposalStatus.EXPIRED
			""")
	List<MatchProposal> findUnexpiredByMatchIdsAndRecipientId(Collection<Long> matchIds, Long recipientId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from MatchProposal p where p.match.id = :matchId and p.status = :status order by p.id")
	List<MatchProposal> findAllByMatchIdAndStatusForUpdate(Long matchId, MatchProposalStatus status);

	@Query(value = "select p from MatchProposal p " + FETCH_MATCH + "where p.recipient.id = :recipientId "
			+ "order by case when " + WAITING + " then p.replyDueAt end nulls last, " + CLOSED_AT + " desc, p.id desc",
			countQuery = "select count(p) from MatchProposal p where p.recipient.id = :recipientId")
	Page<MatchProposal> findReceived(Long recipientId, Instant now, Pageable pageable);

	@Query(value = "select p from MatchProposal p join fetch p.recipient " + FETCH_MATCH + SENT_FILTER
			+ "order by p.id desc",
			countQuery = "select count(p) from MatchProposal p join p.match m " + SENT_FILTER)
	Page<MatchProposal> findSent(Long hostId, Instant closedAfter, Pageable pageable);

	@Query("select p.match.id from MatchProposal p where p.id = :id and p.recipient.id = :recipientId")
	Optional<Long> findMatchIdByIdAndRecipientId(Long id, Long recipientId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from MatchProposal p where p.id = :id and p.recipient.id = :recipientId")
	Optional<MatchProposal> findByIdAndRecipientIdForUpdate(Long id, Long recipientId);
}
