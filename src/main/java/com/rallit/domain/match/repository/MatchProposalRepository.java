package com.rallit.domain.match.repository;

import com.rallit.domain.match.entity.MatchProposal;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchProposalRepository extends JpaRepository<MatchProposal, Long> {

	boolean existsByMatchIdAndRecipientId(Long matchId, Long recipientId);
}
