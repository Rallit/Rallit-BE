package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.dto.request.MatchResultReportRequest;
import com.rallit.domain.match.dto.response.MatchGameResponse;
import com.rallit.domain.match.dto.response.MatchPlayerResultResponse;
import com.rallit.domain.match.dto.response.MatchResultReportSummary;
import com.rallit.domain.match.dto.response.MatchResultResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchAttendance;
import com.rallit.domain.match.entity.MatchGame;
import com.rallit.domain.match.entity.MatchPlayerResult;
import com.rallit.domain.match.entity.MatchResult;
import com.rallit.domain.match.entity.MatchResultReport;
import com.rallit.domain.match.enums.MatchResultStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.exception.MatchResultErrorStatus;
import com.rallit.domain.match.repository.MatchAttendanceRepository;
import com.rallit.domain.match.repository.MatchGameRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.repository.MatchResultReportRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchResultService {

	private final MatchRepository matches;
	private final MatchParticipants participants;
	private final MatchGameRepository games;
	private final MatchAttendanceRepository attendances;
	private final MatchResultReportRepository reports;
	private final MatchResultConfirmation confirmation;
	private final Clock clock;

	@Transactional
	public MatchResultResponse find(Long userId, Long matchId) {
		return respond(played(userId, matches.findByIdForShare(matchId)));
	}

	@Transactional
	public MatchResultResponse addGame(Long userId, Long matchId, MatchGameRequest request) {
		PlayedMatch played = lockOpen(userId, matchId);
		games.save(new MatchGame(played.match(), MatchGameRules.players(request, played.playerIds()),
				request.winnerScore(), request.loserScore(), played.me()));
		return respond(played);
	}

	@Transactional
	public MatchResultResponse editGame(Long userId, Long matchId, Long gameId, long version,
			MatchGameRequest request) {
		PlayedMatch played = lockOpen(userId, matchId);
		findGame(matchId, gameId, version).edit(MatchGameRules.players(request, played.playerIds()),
				request.winnerScore(), request.loserScore(), played.me());
		return respond(played);
	}

	@Transactional
	public MatchResultResponse deleteGame(Long userId, Long matchId, Long gameId, long version) {
		PlayedMatch played = lockOpen(userId, matchId);
		games.delete(findGame(matchId, gameId, version));
		return respond(played);
	}

	@Transactional
	public MatchResultResponse markAttendance(Long userId, Long matchId, Long playerId) {
		PlayedMatch played = lockAttendance(userId, matchId, playerId);
		if (attendances.findByMatchIdAndUserId(matchId, playerId).isEmpty()) {
			attendances.save(new MatchAttendance(played.match(), played.player(playerId), played.me()));
		}
		return respond(played);
	}

	@Transactional
	public MatchResultResponse unmarkAttendance(Long userId, Long matchId, Long playerId) {
		PlayedMatch played = lockAttendance(userId, matchId, playerId);
		attendances.findByMatchIdAndUserId(matchId, playerId).ifPresent(attendances::delete);
		return respond(played);
	}

	@Transactional
	public MatchResultResponse report(Long userId, Long matchId, MatchResultReportRequest request) {
		PlayedMatch played = lock(userId, matchId);
		Match match = played.match();
		if (played.isOpen()) {
			throw new GeneralException(MatchResultErrorStatus.RESULT_NOT_CONFIRMED);
		}
		if (!played.now().isBefore(match.resultReportClosesAt())) {
			throw new GeneralException(MatchResultErrorStatus.REPORT_CLOSED);
		}
		MatchResult result = confirmation.confirm(match, played.players());
		if (result.isVoid()) {
			throw new GeneralException(MatchResultErrorStatus.RESULT_VOID);
		}
		Set<Long> reporterIds = reports.findReporterIdsByMatchId(matchId);
		if (reporterIds.contains(userId)) {
			throw new GeneralException(MatchResultErrorStatus.RESULT_ALREADY_REPORTED);
		}
		reports.save(MatchResultReport.create(match, played.me(), request.reason(), request.detail()));
		if (reporterIds.size() + 1 >= MatchResultReport.requiredCount(played.players().size())) {
			result.voidByReports();
		}
		return respond(played);
	}

	private PlayedMatch lockOpen(Long userId, Long matchId) {
		PlayedMatch played = lock(userId, matchId);
		if (!played.isOpen()) {
			throw new GeneralException(MatchResultErrorStatus.RESULT_INPUT_CLOSED);
		}
		return played;
	}

	private PlayedMatch lockAttendance(Long userId, Long matchId, Long playerId) {
		PlayedMatch played = lockOpen(userId, matchId);
		if (!played.match().isRanked()) {
			throw new GeneralException(MatchResultErrorStatus.ATTENDANCE_RANKED_ONLY);
		}
		if (userId.equals(playerId)) {
			throw new GeneralException(MatchResultErrorStatus.ATTENDANCE_SELF_NOT_ALLOWED);
		}
		if (!played.playerIds().contains(playerId)) {
			throw new GeneralException(MatchResultErrorStatus.PLAYER_NOT_IN_MATCH);
		}
		return played;
	}

	private PlayedMatch lock(Long userId, Long matchId) {
		return played(userId, matches.findByIdForUpdate(matchId));
	}

	private PlayedMatch played(Long userId, Optional<Match> found) {
		Match match = found.filter(candidate -> candidate.getStatus() != MatchStatus.CANCELED)
				.orElseThrow(MatchResultService::notFound);
		var played = new PlayedMatch(match, participants.findAll(match), userId, clock.instant());
		if (played.players().size() < 2 || !played.playerIds().contains(userId)) {
			throw notFound();
		}
		if (played.now().isBefore(match.getCourtSlot().getEndsAt())) {
			throw new GeneralException(MatchResultErrorStatus.MATCH_NOT_ENDED);
		}
		return played;
	}

	private MatchGame findGame(Long matchId, Long gameId, long version) {
		MatchGame game = games.findByIdAndMatchId(gameId, matchId)
				.orElseThrow(() -> new GeneralException(MatchResultErrorStatus.GAME_NOT_FOUND));
		if (game.getVersion() != version) {
			throw new GeneralException(MatchResultErrorStatus.GAME_ALREADY_MODIFIED);
		}
		return game;
	}

	private MatchResultResponse respond(PlayedMatch played) {
		Match match = played.match();
		List<MatchGame> recorded = games.findAllByMatchId(match.getId());
		MatchResult result = confirmation.resultOf(match, played.players(), recorded);
		Set<Long> reporterIds = reports.findReporterIdsByMatchId(match.getId());
		MatchPlayerResult notRecorded = MatchPlayerResult.notRecorded(match.isRanked());
		return new MatchResultResponse(match.getId(), match.isRanked(), status(played, result),
				played.isOpen() ? null : result.getVoidReason(), match.resultConfirmAt(),
				played.players().stream()
						.map(player -> MatchPlayerResultResponse.of(player,
								result.getPlayers().getOrDefault(player.getId(), notRecorded)))
						.toList(),
				recorded.stream().map(MatchGameResponse::from).toList(),
				new MatchResultReportSummary(reporterIds.size(),
						MatchResultReport.requiredCount(played.players().size()),
						reporterIds.contains(played.userId()), match.resultReportClosesAt()));
	}

	private static MatchResultStatus status(PlayedMatch played, MatchResult result) {
		if (played.isOpen()) {
			return MatchResultStatus.OPEN;
		}
		return result.isVoid() ? MatchResultStatus.VOID : MatchResultStatus.CONFIRMED;
	}

	private static GeneralException notFound() {
		return new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND);
	}

	private record PlayedMatch(Match match, List<User> players, Long userId, Instant now) {

		boolean isOpen() {
			return now.isBefore(match.resultConfirmAt());
		}

		User me() {
			return player(userId);
		}

		User player(Long playerId) {
			return players.stream().filter(player -> player.getId().equals(playerId)).findFirst().orElseThrow();
		}

		Set<Long> playerIds() {
			return players.stream().map(User::getId).collect(Collectors.toSet());
		}
	}
}
