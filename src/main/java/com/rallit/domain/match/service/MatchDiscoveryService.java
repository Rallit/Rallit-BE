package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

import com.rallit.domain.match.dto.request.MatchListFilter;
import com.rallit.domain.match.dto.response.HostMatchListItemResponse;
import com.rallit.domain.match.dto.response.MatchDetailResponse;
import com.rallit.domain.match.dto.response.MatchListItemResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchSort;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchApplicationRepository.MatchApplicationCount;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.region.entity.Area;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.entity.Ntrp;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.TimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MatchDiscoveryService {

	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final MatchApplicationEligibility eligibility;
	private final UserRepository users;
	private final AreaRepository areas;
	private final Clock clock;

	public PageResponse<MatchListItemResponse> list(Long userId, MatchListFilter filter, MatchSort sort,
			int page, int size) {
		requireValidTime(filter);
		requireValidNtrp(filter);
		requireSupportedAreas(filter.areaCodes());
		var viewer = users.findById(userId).orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
		boolean recommended = sort == MatchSort.RECOMMENDED;
		var activityAreaCodes = recommended
				? viewer.getActivityAreas().stream().map(Area::getCode).toList() : List.<String>of();
		var now = now();
		var dates = filter.dates();
		var from = dates.isEmpty() ? now : startOfDay(Collections.min(dates));
		var before = dates.isEmpty() ? now : startOfDay(Collections.max(dates).plusDays(1));
		var result = matches.findRecruitingMatches(MatchStatus.RECRUITING, now,
				filter.matchTypes().isEmpty(), filter.matchTypes(), dates.isEmpty(), from, before, dates,
				filter.startTimeFrom(), filter.endMinuteOfDay() == null,
				Objects.requireNonNullElse(filter.endMinuteOfDay(), 0),
				filter.areaCodes().isEmpty(), filter.areaCodes(),
				Objects.requireNonNullElse(filter.minNtrp(), Ntrp.LOWEST),
				Objects.requireNonNullElse(filter.maxNtrp(), Ntrp.HIGHEST),
				filter.sameGenderOnly(), filter.applicableOnly(), userId, viewer.getGender(),
				MatchApplicationStatus.REAPPLY_BLOCKING, recommended, activityAreaCodes, viewer.getNtrp(),
				PageRequest.of(page, size));
		return respond(result, MatchListItemResponse::from);
	}

	public PageResponse<HostMatchListItemResponse> myRecruitingMatches(Long hostId, int page, int size) {
		return respond(matches.findRecruitingMatchesByHostId(hostId, true, MatchStatus.RECRUITING, now(),
				PageRequest.of(page, size)), HostMatchListItemResponse::from);
	}

	public PageResponse<MatchListItemResponse> publicRecruitingMatchesOf(Long hostId, int page, int size) {
		return respond(matches.findRecruitingMatchesByHostId(hostId, false, MatchStatus.RECRUITING, now(),
				PageRequest.of(page, size)), MatchListItemResponse::from);
	}

	public MatchDetailResponse detail(Long matchId, Long userId) {
		var now = now();
		var match = matches.findDiscoveryDetail(matchId, userId, MatchStatus.RECRUITING, now)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		var applicant = users.findById(userId).orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
		var reason = eligibility.blockReason(match, applicant, now);
		long count = occupiedSeats(List.of(matchId)).getOrDefault(matchId, 0L);
		return MatchDetailResponse.from(match, count,
				MatchApplicationEligibility.isWithinRecruitmentWindow(match, now), reason.orElse(null),
				YearMonth.from(now.atZone(TimeConfig.SERVICE_ZONE)));
	}

	private void requireValidTime(MatchListFilter filter) {
		if (filter.endMinuteOfDay() != null
				&& filter.startTimeFrom().get(ChronoField.MINUTE_OF_DAY) >= filter.endMinuteOfDay()) {
			throw new GeneralException(MatchErrorStatus.MATCH_INVALID_TIME_RANGE);
		}
	}

	private void requireValidNtrp(MatchListFilter filter) {
		var min = filter.minNtrp();
		var max = filter.maxNtrp();
		if ((min != null && !Ntrp.isSupported(min)) || (max != null && !Ntrp.isSupported(max))
				|| (min != null && max != null && min.compareTo(max) > 0)) {
			throw new GeneralException(MatchErrorStatus.MATCH_INVALID_SEARCH_NTRP);
		}
	}

	private void requireSupportedAreas(Set<String> areaCodes) {
		if (!areaCodes.isEmpty() && areas.findAllByCodeIn(areaCodes).size() != areaCodes.size()) {
			throw new GeneralException(MatchErrorStatus.MATCH_INVALID_SEARCH_AREA);
		}
	}

	private <T> PageResponse<T> respond(Page<Match> page, BiFunction<Match, Long, T> view) {
		MatchPageRange.requireInRange(page);
		var counts = occupiedSeats(page.stream().map(Match::getId).toList());
		return PageResponse.from(page.map(match -> view.apply(match, counts.getOrDefault(match.getId(), 0L))));
	}

	private Map<Long, Long> occupiedSeats(List<Long> ids) {
		if (ids.isEmpty()) {
			return Map.of();
		}
		return applications.countByMatchIdsAndStatuses(ids, MatchApplicationStatus.SEAT_OCCUPYING).stream()
				.collect(Collectors.toMap(MatchApplicationCount::getMatchId, MatchApplicationCount::getCount));
	}

	private static Instant startOfDay(LocalDate date) {
		return date.atStartOfDay(TimeConfig.SERVICE_ZONE).toInstant();
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
