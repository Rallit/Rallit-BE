package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.EnumSet;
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
import com.rallit.domain.user.entity.User;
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

	private static final Set<MatchStatus> HOST_LISTABLE_STATUSES =
			EnumSet.of(MatchStatus.RECRUITING, MatchStatus.CONFIRMED);

	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final MatchApplicationEligibility eligibility;
	private final MatchProposalEligibility proposalEligibility;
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
				filter.sameGenderOnly(), filter.applicableOnly(), filter.rankedOnly(), userId, viewer.getGender(),
				MatchApplicationStatus.REAPPLY_BLOCKING, recommended, activityAreaCodes, viewer.getNtrp(),
				PageRequest.of(page, size));
		return listItems(result);
	}

	public PageResponse<MatchListItemResponse> hostedBy(Long hostId, int page, int size) {
		return listItems(recruitingMatches(hostId, now(), page, size));
	}

	public PageResponse<HostMatchListItemResponse> hostedByMe(Long userId, List<MatchStatus> statuses,
			Long recipientUserId, int page, int size) {
		boolean byStatus = statuses != null && !statuses.isEmpty();
		if (byStatus && (recipientUserId != null || !HOST_LISTABLE_STATUSES.containsAll(statuses))) {
			throw new GeneralException(ErrorStatus._BAD_REQUEST);
		}
		if (recipientUserId != null) {
			return hostedForProposal(userId, recipientUserId, page, size);
		}
		var result = byStatus ? hostedMatches(userId, statuses, page, size)
				: recruitingMatches(userId, now(), page, size);
		return listItems(result, HostMatchListItemResponse::from);
	}

	private PageResponse<HostMatchListItemResponse> hostedForProposal(Long userId, Long recipientUserId, int page,
			int size) {
		var proposer = users.findById(userId).orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
		var recipient = proposalEligibility.findRecipient(proposer, recipientUserId);
		var now = now();
		var result = recruitingMatches(userId, now, page, size);
		var blockReasons = proposalEligibility.blockReasons(result.getContent(), recipient, now);
		return listItems(result, (match, occupiedSeats) -> HostMatchListItemResponse.forProposal(match, occupiedSeats,
				blockReasons.get(match.getId())));
	}

	private Page<Match> recruitingMatches(Long hostId, Instant now, int page, int size) {
		return matches.findRecruitingMatchesByHostId(hostId, MatchStatus.RECRUITING, now, PageRequest.of(page, size));
	}

	private Page<Match> hostedMatches(Long hostId, List<MatchStatus> statuses, int page, int size) {
		var today = LocalDate.ofInstant(clock.instant(), TimeConfig.SERVICE_ZONE);
		var listed = EnumSet.copyOf(statuses);
		if (listed.contains(MatchStatus.CONFIRMED)) {
			listed.add(MatchStatus.COMPLETED);
		}
		return matches.findMatchesByHostIdAndStatuses(hostId, listed, startOfDay(today), PageRequest.of(page, size));
	}

	public MatchDetailResponse detail(Long matchId, Long userId) {
		var now = now();
		var match = matches.findDiscoveryDetail(matchId)
				.orElseThrow(() -> new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND));
		var applicant = users.findById(userId).orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
		var statuses = eligibility.reapplyBlockingStatuses(match, applicant);
		requireDetailViewer(match, applicant, statuses, now);
		boolean recruitmentOpen = MatchApplicationEligibility.closedReason(match, now).isEmpty();
		var blockReason = recruitmentOpen ? eligibility.blockReason(match, applicant, now, statuses).orElse(null)
				: MatchErrorStatus.MATCH_RECRUITMENT_CLOSED;
		var myApplicationStatus = statuses.stream().filter(MatchApplicationStatus.ACTIVE::contains)
				.findFirst().orElse(null);
		var seatedApplications = applications.findAllWithApplicantByMatchIdAndStatusIn(matchId,
				MatchApplicationStatus.SEAT_OCCUPYING);
		return MatchDetailResponse.from(match, seatedApplications, recruitmentOpen, blockReason, myApplicationStatus,
				YearMonth.from(now.atZone(TimeConfig.SERVICE_ZONE)));
	}

	private void requireDetailViewer(Match match, User viewer, List<MatchApplicationStatus> viewerStatuses,
			Instant now) {
		if (!match.isVisibleToEveryone(now) && !match.getHost().getId().equals(viewer.getId())
				&& viewerStatuses.stream().noneMatch(MatchApplicationStatus.SEAT_OCCUPYING::contains)
				&& !applications.existsExpiredOrClosedByMatchCancellation(match.getId(), viewer.getId())) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_FOUND);
		}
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

	private PageResponse<MatchListItemResponse> listItems(Page<Match> page) {
		return listItems(page, MatchListItemResponse::from);
	}

	private <T> PageResponse<T> listItems(Page<Match> page, BiFunction<Match, Long, T> toItem) {
		MatchPageRange.requireInRange(page);
		var counts = occupiedSeats(page.stream().map(Match::getId).toList());
		return PageResponse.from(page.map(match -> toItem.apply(match, counts.getOrDefault(match.getId(), 0L))));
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
