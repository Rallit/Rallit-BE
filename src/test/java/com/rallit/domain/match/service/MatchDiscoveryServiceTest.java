package com.rallit.domain.match.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import com.rallit.domain.match.dto.response.MatchDetailResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.support.EntityFixtures;
import org.junit.jupiter.api.Test;

class MatchDiscoveryServiceTest {

	private static final long MATCH_ID = 1L;
	private static final long HOST_ID = 2L;
	private static final long APPLICANT_ID = 3L;

	private final MatchApplicationRepository applications = mock(MatchApplicationRepository.class);

	@Test
	void detailStaysConsistentWhenMyApplicationIsCreatedDuringTheRequest() {
		myApplicationStatusesChange(List.of(), List.of(MatchApplicationStatus.PENDING));

		var detail = detail();

		assertThat(detail.canApply()).isTrue();
		assertThat(detail.myApplicationStatus()).isNull();
	}

	@Test
	void detailStaysConsistentWhenMyApplicationIsCanceledDuringTheRequest() {
		myApplicationStatusesChange(List.of(MatchApplicationStatus.PENDING), List.of());

		var detail = detail();

		assertThat(detail.applicationBlockReason()).isEqualTo("APPLICATION_DUPLICATED");
		assertThat(detail.myApplicationStatus()).isEqualTo(MatchApplicationStatus.PENDING);
	}

	@Test
	void confirmedDetailStaysConsistentWhenMyParticipationIsCanceledDuringTheRequest() {
		myApplicationStatusesChange(List.of(MatchApplicationStatus.CONFIRMED), List.of());
		var match = match();
		match.confirmIfFilled(match.getMaleRecruitCount(), match.getFemaleRecruitCount(), EntityFixtures.MATCH_STARTS_AT);

		var detail = detail(match);

		assertThat(detail.matchStatus()).isEqualTo(MatchStatus.CONFIRMED);
		assertThat(detail.myApplicationStatus()).isEqualTo(MatchApplicationStatus.CONFIRMED);
	}

	@Test
	void recruitingDetailIsOpenToOtherMembersRightBeforeTheMatchStarts() {
		var match = match();

		var detail = detail(match, match.getCourtSlot().getStartsAt().minus(1, ChronoUnit.MICROS));

		assertThat(detail.matchStatus()).isEqualTo(MatchStatus.RECRUITING);
		assertThat(detail.recruitmentOpen()).isFalse();
	}

	@Test
	void recruitingDetailIsHiddenFromOtherMembersFromTheStartTime() {
		var match = match();

		assertThatThrownBy(() -> detail(match, match.getCourtSlot().getStartsAt()))
				.isInstanceOfSatisfying(GeneralException.class,
						failure -> assertThat(failure.getCode()).isEqualTo(MatchErrorStatus.MATCH_NOT_FOUND));
	}

	private void myApplicationStatusesChange(List<MatchApplicationStatus> before, List<MatchApplicationStatus> after) {
		when(applications.findStatusesByMatchIdAndApplicantIdAndStatusIn(any(), anyLong(), any()))
				.thenReturn(before, after);
	}

	private MatchDetailResponse detail() {
		return detail(match());
	}

	private static Match match() {
		var host = user(HOST_ID, Gender.MALE);
		return EntityFixtures.match(
				EntityFixtures.courtSlot(EntityFixtures.court(), host, "1", EntityFixtures.MATCH_STARTS_AT), host);
	}

	private MatchDetailResponse detail(Match match) {
		return detail(match, match.getRecruitmentDeadline().minus(Duration.ofDays(1)));
	}

	private MatchDetailResponse detail(Match match, Instant now) {
		var applicant = user(APPLICANT_ID, Gender.FEMALE);
		var matches = mock(MatchRepository.class);
		when(matches.findDiscoveryDetail(MATCH_ID)).thenReturn(Optional.of(match));
		var users = mock(UserRepository.class);
		when(users.findById(APPLICANT_ID)).thenReturn(Optional.of(applicant));
		var clock = Clock.fixed(now, ZoneOffset.UTC);
		return new MatchDiscoveryService(matches, applications, new MatchApplicationEligibility(applications),
				mock(MatchProposalEligibility.class), users, mock(AreaRepository.class), clock).detail(MATCH_ID, APPLICANT_ID);
	}

	private static User user(long id, Gender gender) {
		var user = mock(User.class);
		when(user.getId()).thenReturn(id);
		when(user.getGender()).thenReturn(gender);
		return user;
	}
}
