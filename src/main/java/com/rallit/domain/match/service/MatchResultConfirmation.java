package com.rallit.domain.match.service;

import java.time.Clock;
import java.util.List;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchGame;
import com.rallit.domain.match.entity.MatchResult;
import com.rallit.domain.match.repository.MatchAttendanceRepository;
import com.rallit.domain.match.repository.MatchGameRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.repository.MatchResultRepository;
import com.rallit.domain.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MatchResultConfirmation {

	private static final int TIMEOUT_SECONDS = 5;

	private final MatchRepository matches;
	private final MatchParticipants participants;
	private final MatchGameRepository games;
	private final MatchAttendanceRepository attendances;
	private final MatchResultRepository results;
	private final Clock clock;

	public List<Long> findDueMatchIds() {
		return results.findUnconfirmedMatchIds(clock.instant().minus(Match.RESULT_CONFIRM_PERIOD));
	}

	@Transactional(timeout = TIMEOUT_SECONDS)
	public void confirm(Long matchId) {
		Match match = matches.findByIdForUpdate(matchId).orElseThrow();
		confirm(match, participants.findAll(match));
	}

	MatchResult confirm(Match lockedMatch, List<User> players) {
		return results.findByMatchId(lockedMatch.getId()).orElseGet(() -> results.save(
				judge(lockedMatch, players, games.findAllByMatchId(lockedMatch.getId()))));
	}

	MatchResult resultOf(Match match, List<User> players, List<MatchGame> recorded) {
		return results.findByMatchId(match.getId()).orElseGet(() -> judge(match, players, recorded));
	}

	private MatchResult judge(Match match, List<User> players, List<MatchGame> recorded) {
		return new MatchResult(match, MatchResultJudge.judge(players.stream().map(User::getId).toList(), recorded,
				attendances.findUserIdsByMatchId(match.getId()), match.isRanked()));
	}
}
