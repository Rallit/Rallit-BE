package com.rallit.domain.match.service;

import java.time.Instant;

import com.rallit.domain.match.repository.MatchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchCancellationService {

	private final MatchRepository matches;

	@Transactional(propagation = Propagation.MANDATORY)
	public void cancelByRejectedEvidence(Long courtSlotId, String reason, Instant now) {
		matches.findByCourtSlotIdForUpdate(courtSlotId).ifPresent(match -> match.cancel(reason, now));
	}
}
