package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchConfirmationType;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.user.dto.ProfileImageResponse;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class MatchDiscoveryIntegrationTest extends IntegrationTestSupport {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	@Autowired private MockMvc mvc;
	@Autowired private ObjectMapper json;
	@Autowired private TokenSessionService sessions;
	@Autowired private UserRepository users;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private Clock clock;

	@Test
	void listDetailAndApplicationUseTheSameMatchId() throws Exception {
		String bearer = bearer(activeUser());
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(0));

		createRecruitingMatches(date);
		String list = mvc.perform(get("/api/v1/matches").header("Authorization", bearer)
						.param("dates", date.toString()).param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("COMMON200"))
				.andExpect(jsonPath("$.result.items", hasSize(1)))
				.andExpect(jsonPath("$.result.items[0].currentParticipantCount").value(1))
				.andExpect(jsonPath("$.result.items[0].startsAt").value(date + "T01:00:00Z"))
				.andExpect(jsonPath("$.result.page").value(0))
				.andExpect(jsonPath("$.result.size").value(1))
				.andExpect(jsonPath("$.result.hasNext").value(true))
				.andExpect(jsonPath("$.result.totalElements").value(3))
				.andReturn().getResponse().getContentAsString();
		long matchId = json.readTree(list).path("result").path("items").get(0).path("matchId").asLong();

		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.matchId").value(matchId))
				.andExpect(jsonPath("$.result.endsAt").value(date + "T03:00:00Z"))
				.andExpect(jsonPath("$.result.recruitmentDeadline").value(date.minusDays(1) + "T23:00:00Z"))
				.andExpect(jsonPath("$.result.participationFee").value(3500))
				.andExpect(jsonPath("$.result.paymentAmount").value(4500))
				.andExpect(jsonPath("$.result.canApply").value(true))
				.andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()))
				.andExpect(jsonPath("$.result.court.address").isString())
				.andExpect(jsonPath("$.result.host.experienceYears")
						.value((int) ChronoUnit.YEARS.between(EntityFixtures.TENNIS_STARTED_ON, YearMonth.from(clock.instant().atZone(SEOUL)))));
		var application = mvc.perform(post("/api/v1/matches/{matchId}/applications", matchId)
						.header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
						.content("{\"refundPolicyAgreed\":true}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.result.matchId").value(matchId))
				.andExpect(jsonPath("$.result.status").value("PENDING"))
				.andReturn().getResponse();

		mvc.perform(get("/api/v1/users/me/applications").header("Authorization", bearer)
						.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].matchId").value(matchId))
				.andExpect(jsonPath("$.result.items[0].startsAt").value(date + "T01:00:00Z"))
				.andExpect(jsonPath("$.result.items[0].endsAt").value(date + "T03:00:00Z"));
		mvc.perform(get(application.getHeader("Location")).header("Authorization", bearer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.match.startsAt").value(date + "T01:00:00Z"))
				.andExpect(jsonPath("$.result.match.endsAt").value(date + "T03:00:00Z"))
				.andExpect(jsonPath("$.result.match.recruitmentDeadline").value(date.minusDays(1) + "T23:00:00Z"));

		assertThat(jdbc.queryForObject("select count(*) from match_application where match_id = ? and status = 'PENDING'",
				Long.class, matchId)).isEqualTo(1L);
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(3))
				.andExpect(jsonPath("$.result.items[0].matchId").value(matchId))
				.andExpect(jsonPath("$.result.items[0].currentParticipantCount").value(1));
		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("APPLICATION_DUPLICATED"))
				.andExpect(jsonPath("$.result.myApplicationStatus").value("PENDING"));
	}

	@Test
	void rejectsPagesBeyondFilteredResults() throws Exception {
		String bearer = bearer(activeUser());
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		createRecruitingMatches(date);

		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("size", "1").param("page", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.hasNext").value(false));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("matchTypes", "SINGLES").param("size", "1").param("page", "0"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(1))
				.andExpect(jsonPath("$.result.hasNext").value(false));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("matchTypes", "SINGLES").param("size", "1").param("page", "1"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_PAGE_OUT_OF_RANGE"));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("matchTypes", "DOUBLES").param("page", "0"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items", hasSize(0)));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("matchTypes", "DOUBLES").param("page", "1"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_PAGE_OUT_OF_RANGE"));
	}

	@Test
	void rejectsBlankMatchTypesAndAcceptsRepeatedValues() throws Exception {
		String bearer = bearer(activeUser());
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		createRecruitingMatches(date);

		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("matchTypes", "SINGLES,"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("matchTypes", "SINGLES", ""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("matchTypes", "SINGLES", "SINGLES", "SINGLES", "SINGLES", "SINGLES", "SINGLES"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(1));
	}

	@Test
	void filtersApplicantEligibilityBeforeCountingAndPaging() throws Exception {
		User viewer = activeUser();
		String bearer = bearer(viewer);
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		var fixtures = createRecruitingMatches(date);

		long singlesId = fixtures.singlesId();
		long rallyId = fixtures.rallyId();
		long doublesId = fixtures.doublesId();
		mvc.perform(post("/api/v1/matches/{matchId}/applications", singlesId)
						.header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
						.content("{\"refundPolicyAgreed\":true}"))
				.andExpect(status().isCreated());
		jdbc.update("update match set host_user_id = ? where id = ?", viewer.getId(), rallyId);
		jdbc.update("update match set female_recruit_count = 1 where id = ?", doublesId);
		jdbc.update("""
				insert into match_application (match_id, applicant_user_id, applicant_gender, status,
					refund_policy_agreed_at, accept_due_at, created_at, updated_at)
				values (?, ?, 'FEMALE', 'PENDING', now(), now() + interval '1 hour', now(), now())
				""", doublesId, activeUser().getId());

		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("size", "1").param("applicableOnly", "false"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(3))
				.andExpect(jsonPath("$.result.items[0].matchId").value(singlesId));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("size", "1").param("applicableOnly", "true"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(1))
				.andExpect(jsonPath("$.result.hasNext").value(false))
				.andExpect(jsonPath("$.result.items[0].matchId").value(doublesId));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("size", "1").param("page", "1").param("applicableOnly", "true"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_PAGE_OUT_OF_RANGE"));

		jdbc.update("update match_application set status = 'PAYMENT_PENDING' where match_id = ?", doublesId);
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("applicableOnly", "true"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(1))
				.andExpect(jsonPath("$.result.items[0].matchId").value(doublesId));
		for (String occupying : List.of("PAYMENT_REPORTED", "CONFIRMED")) {
			jdbc.update("update match_application set status = ? where match_id = ?", occupying, doublesId);
			mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
							.param("applicableOnly", "true"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.totalElements").value(0))
					.andExpect(jsonPath("$.result.items", hasSize(0)));
		}
	}

	@Test
	void applicableOnlyChecksTheViewersRecruitmentGenderAndKeepsMatchTypeFilter() throws Exception {
		String bearer = bearer(users.saveAndFlush(EntityFixtures.user(entityManager,
				"탐색" + UUID.randomUUID().toString().substring(0, 8), Gender.MALE)));
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		var fixtures = createRecruitingMatches(date);

		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("matchTypes", "SINGLES", "RALLY").param("applicableOnly", "true"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(1))
				.andExpect(jsonPath("$.result.items[0].matchId").value(fixtures.rallyId()));
	}

	@Test
	void rejectsInvalidCalendarDatesAndYearsOutsideFourDigits() throws Exception {
		String bearer = bearer(activeUser());
		for (String date : new String[]{"+999999999-12-31", "+500000-01-01", "0000-01-01", "2026-02-30"}) {
			mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("COMMON400"));
		}

		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", "9999-12-31"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(0));
	}

	@Test
	void filtersByEntireTimeRangeAndMatchType() throws Exception {
		String bearer = bearer(activeUser());
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		createRecruitingMatches(date);
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("startTimeFrom", "10:00").param("startTimeTo", "12:00")
						.param("matchTypes", "SINGLES", "RALLY"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(1))
				.andExpect(jsonPath("$.result.items[0].matchTypes[0]").value("SINGLES"));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("startTimeFrom", "10:00").param("startTimeTo", "11:00"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(0));
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("startTimeFrom", "12:00").param("startTimeTo", "11:00"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_INVALID_TIME_RANGE"));
	}

	@Test
	void checksOnboardingAndShowsRecruitingMatches() throws Exception {
		mvc.perform(get("/api/v1/matches")).andExpect(status().isUnauthorized());
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		User onboarding = User.signUp("대기" + suffix, "pending-" + suffix + "@example.test");
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer(users.saveAndFlush(onboarding))))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("MATCH_ONBOARDING_REQUIRED"));

		String bearer = bearer(activeUser(Gender.FEMALE));
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		var matches = createRecruitingMatches(date);
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString())
						.param("applicableOnly", "true"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(3))
				.andExpect(jsonPath("$.result.items[*].evidenceVerified", hasSize(0)));
		mvc.perform(get("/api/v1/matches/{matchId}", matches.singlesId()).header("Authorization", bearer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.canApply").value(true))
				.andExpect(jsonPath("$.result.evidenceVerified").doesNotExist());

		changeStatus(matches.singlesId(), MatchStatus.CANCELED);
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2));
		mvc.perform(get("/api/v1/matches/{matchId}", matches.singlesId()).header("Authorization", bearer))
				.andExpect(status().isNotFound());
	}

	@Test
	void detailOmitsCourtFacilityInformation() throws Exception {
		String bearer = bearer(activeUser());
		var matches = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7));

		mvc.perform(get("/api/v1/matches/{matchId}", matches.singlesId()).header("Authorization", bearer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.court.latitude").isNumber())
				.andExpect(jsonPath("$.result.court.longitude").isNumber())
				.andExpect(jsonPath("$.result.court.hasParking").doesNotExist())
				.andExpect(jsonPath("$.result.court.hasShower").doesNotExist())
				.andExpect(jsonPath("$.result.court.facilityNotes").doesNotExist())
				.andExpect(jsonPath("$.result.court.facilities").doesNotExist());
	}

	@Test
	void detailReturnsCourtKakaoPlaceIdOrNullWhenCourtIsNotLinked() throws Exception {
		String bearer = bearer(activeUser());
		var matches = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7));

		mvc.perform(get("/api/v1/matches/{matchId}", matches.singlesId()).header("Authorization", bearer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.court.kakaoPlaceId").value(nullValue()));

		jdbc.update("update court set kakao_place_id = ? where id = ?", "8152837", matches.courtId());
		entityManager.clear();
		mvc.perform(get("/api/v1/matches/{matchId}", matches.singlesId()).header("Authorization", bearer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.court.kakaoPlaceId").value("8152837"));
	}

	@Test
	void detailExplainsGenderCapacityAndRecruitmentDeadline() throws Exception {
		User viewer = activeUser();
		String bearer = bearer(viewer);
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		long matchId = createRecruitingMatches(date).singlesId();
		User accepted = activeUser();
		jdbc.update("""
				insert into match_application (match_id, applicant_user_id, applicant_gender, status,
					refund_policy_agreed_at, accept_due_at, created_at, updated_at)
				values (?, ?, 'FEMALE', 'CONFIRMED', now(), now() + interval '1 hour', now(), now())
				""", matchId, accepted.getId());
		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("RECRUITMENT_FULL"));
		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer(accepted)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.applicationBlockReason").value("APPLICATION_DUPLICATED"));

		closeRecruitment(matchId, date);
		mvc.perform(get("/api/v1/matches").header("Authorization", bearer).param("dates", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2));
		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.recruitmentOpen").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("MATCH_RECRUITMENT_CLOSED"));
	}

	@ParameterizedTest
	@EnumSource(value = MatchApplicationStatus.class,
			names = {"PENDING", "PAYMENT_PENDING", "PAYMENT_REPORTED", "CONFIRMED"})
	void detailReturnsMyActiveApplicationStatusEvenAfterRecruitmentCloses(MatchApplicationStatus status)
			throws Exception {
		User viewer = activeUser();
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		long matchId = createRecruitingMatches(date).doublesId();
		saveApplication(matchId, viewer, status);

		detail(matchId, viewer)
				.andExpect(jsonPath("$.result.myApplicationStatus").value(status.name()))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("APPLICATION_DUPLICATED"));

		closeRecruitment(matchId, date);
		detail(matchId, viewer)
				.andExpect(jsonPath("$.result.myApplicationStatus").value(status.name()))
				.andExpect(jsonPath("$.result.recruitmentOpen").value(false))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("MATCH_RECRUITMENT_CLOSED"));
	}

	@ParameterizedTest
	@EnumSource(value = MatchApplicationStatus.class, names = {"REJECTED", "CANCELED", "EXPIRED"})
	void detailReturnsNullForMyClosedApplicationEvenAfterRecruitmentCloses(MatchApplicationStatus status)
			throws Exception {
		User viewer = activeUser();
		LocalDate date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7);
		long matchId = createRecruitingMatches(date).singlesId();
		saveApplication(matchId, viewer, status);

		detail(matchId, viewer).andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()));

		closeRecruitment(matchId, date);
		detail(matchId, viewer).andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()));
	}

	@Test
	void detailReturnsTheNewApplicationStatusAfterReapplying() throws Exception {
		User viewer = activeUser();
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).singlesId();
		saveApplication(matchId, viewer, MatchApplicationStatus.EXPIRED);
		saveApplication(matchId, viewer, MatchApplicationStatus.CANCELED);
		saveApplication(matchId, viewer, MatchApplicationStatus.PAYMENT_PENDING);

		detail(matchId, viewer).andExpect(jsonPath("$.result.myApplicationStatus").value("PAYMENT_PENDING"));
	}

	@Test
	void detailReturnsOnlyMyApplicationStatusForTheRequestedMatch() throws Exception {
		User applicant = activeUser();
		var matches = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7));
		saveApplication(matches.doublesId(), applicant, MatchApplicationStatus.CONFIRMED);
		saveApplication(matches.singlesId(), applicant, MatchApplicationStatus.PENDING);
		User host = hostOf(matches.singlesId());

		detail(matches.doublesId(), applicant)
				.andExpect(jsonPath("$.result.myApplicationStatus").value("CONFIRMED"));
		detail(matches.singlesId(), applicant)
				.andExpect(jsonPath("$.result.myApplicationStatus").value("PENDING"));
		detail(matches.rallyId(), applicant)
				.andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()));
		detail(matches.singlesId(), activeUser())
				.andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()));
		detail(matches.singlesId(), host)
				.andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("HOST_NOT_ALLOWED"));
	}

	@Test
	void detailListsTheHostAndSeatedApplicantsInApplicationOrder() throws Exception {
		User confirmed = activeUser(Gender.MALE);
		User reported = activeUser();
		jdbc.update("update users set profile_image_key = 'profiles/test.jpg', ntrp = 2.5 where id = ?", reported.getId());
		jdbc.update("update users set tennis_started_on = null where id = ?", confirmed.getId());
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).doublesId();
		for (var status : List.of(MatchApplicationStatus.PENDING, MatchApplicationStatus.PAYMENT_PENDING,
				MatchApplicationStatus.REJECTED, MatchApplicationStatus.CANCELED, MatchApplicationStatus.EXPIRED)) {
			saveApplication(matchId, activeUser(), status);
		}
		saveApplication(matchId, reported, MatchApplicationStatus.PAYMENT_REPORTED);
		saveApplication(matchId, confirmed, MatchApplicationStatus.CONFIRMED);
		User host = hostOf(matchId);
		int experienceYears = (int) ChronoUnit.YEARS.between(EntityFixtures.TENNIS_STARTED_ON,
				YearMonth.from(clock.instant().atZone(SEOUL)));

		detail(matchId, activeUser())
				.andExpect(jsonPath("$.result.currentParticipantCount").value(3))
				.andExpect(jsonPath("$.result.participants", hasSize(3)))
				.andExpect(jsonPath("$.result.participants[0].userId").value(host.getId()))
				.andExpect(jsonPath("$.result.participants[0].nickname").value(host.getNickname()))
				.andExpect(jsonPath("$.result.participants[0].profileImageUrl").value(nullValue()))
				.andExpect(jsonPath("$.result.participants[0].experienceYears").value(experienceYears))
				.andExpect(jsonPath("$.result.participants[0].ntrp").value(3.0))
				.andExpect(jsonPath("$.result.participants[0].host").value(true))
				.andExpect(jsonPath("$.result.participants[1].userId").value(reported.getId()))
				.andExpect(jsonPath("$.result.participants[1].nickname").value(reported.getNickname()))
				.andExpect(jsonPath("$.result.participants[1].profileImageUrl")
						.value(ProfileImageResponse.urlFor(reported.getId())))
				.andExpect(jsonPath("$.result.participants[1].experienceYears").value(experienceYears))
				.andExpect(jsonPath("$.result.participants[1].ntrp").value(2.5))
				.andExpect(jsonPath("$.result.participants[1].host").value(false))
				.andExpect(jsonPath("$.result.participants[1].status").doesNotExist())
				.andExpect(jsonPath("$.result.participants[2].userId").value(confirmed.getId()))
				.andExpect(jsonPath("$.result.participants[2].experienceYears").value(nullValue()))
				.andExpect(jsonPath("$.result.participants[2].host").value(false));
	}

	@Test
	void canceledMatchDetailListsOnlyTheHost() throws Exception {
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).doublesId();
		saveApplication(matchId, activeUser(), MatchApplicationStatus.PAYMENT_REPORTED);
		saveApplication(matchId, activeUser(), MatchApplicationStatus.CONFIRMED);
		cancelMatch(matchId);
		User host = hostOf(matchId);

		detail(matchId, host)
				.andExpect(jsonPath("$.result.matchStatus").value("CANCELED"))
				.andExpect(jsonPath("$.result.currentParticipantCount").value(1))
				.andExpect(jsonPath("$.result.participants", hasSize(1)))
				.andExpect(jsonPath("$.result.participants[0].userId").value(host.getId()));
	}

	@ParameterizedTest
	@EnumSource(MatchConfirmationType.class)
	void confirmedMatchDetailIsOpenToTheHostAndConfirmedParticipantsBeforeTheDeadline(MatchConfirmationType type)
			throws Exception {
		User participant = activeUser();
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).singlesId();
		saveApplication(matchId, participant, MatchApplicationStatus.CONFIRMED);
		confirmMatch(matchId, type);

		detail(matchId, participant)
				.andExpect(jsonPath("$.result.matchStatus").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.recruitmentOpen").value(false))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("MATCH_RECRUITMENT_CLOSED"))
				.andExpect(jsonPath("$.result.myApplicationStatus").value("CONFIRMED"));
		detail(matchId, hostOf(matchId))
				.andExpect(jsonPath("$.result.matchStatus").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.recruitmentOpen").value(false))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("MATCH_RECRUITMENT_CLOSED"))
				.andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()));
	}

	@Test
	void confirmedMatchDetailIsOpenToAnApplicantWaitingForPaymentConfirmation() throws Exception {
		User reporter = activeUser();
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).singlesId();
		saveApplication(matchId, reporter, MatchApplicationStatus.PAYMENT_REPORTED);
		confirmMatch(matchId, MatchConfirmationType.CURRENT_PLAYERS);

		detail(matchId, reporter)
				.andExpect(jsonPath("$.result.matchStatus").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.myApplicationStatus").value("PAYMENT_REPORTED"));
	}

	@ParameterizedTest
	@EnumSource(MatchConfirmationType.class)
	void confirmedMatchDetailStaysHiddenFromEveryoneElse(MatchConfirmationType type) throws Exception {
		User rejected = activeUser();
		User canceled = activeUser();
		User stranger = activeUser();
		var matches = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7));
		long matchId = matches.singlesId();
		saveApplication(matchId, activeUser(), MatchApplicationStatus.CONFIRMED);
		saveApplication(matchId, rejected, MatchApplicationStatus.REJECTED);
		saveApplication(matchId, canceled, MatchApplicationStatus.CANCELED);
		saveApplication(matches.doublesId(), stranger, MatchApplicationStatus.CONFIRMED);
		confirmMatch(matchId, type);

		for (User viewer : List.of(rejected, canceled, stranger)) {
			detailNotFound(matchId, viewer);
		}
		mvc.perform(post("/api/v1/matches/{matchId}/applications", matchId)
						.header("Authorization", bearer(stranger)).contentType(MediaType.APPLICATION_JSON)
						.content("{\"refundPolicyAgreed\":true}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));
	}

	@ParameterizedTest
	@CsvSource({"RECRUITING, PT0S", "CONFIRMED, PT0S", "RECRUITING, P30D", "CONFIRMED, P30D", "COMPLETED, P30D"})
	void startedMatchDetailStaysOpenToTheHostAndConfirmedParticipants(MatchStatus status, Duration sinceStart)
			throws Exception {
		User participant = activeUser();
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).singlesId();
		saveApplication(matchId, participant, MatchApplicationStatus.CONFIRMED);
		changeStatus(matchId, status);
		startMatch(matchId, sinceStart);

		detail(matchId, participant)
				.andExpect(jsonPath("$.result.matchStatus").value(status.name()))
				.andExpect(jsonPath("$.result.currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.recruitmentOpen").value(false))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("MATCH_RECRUITMENT_CLOSED"))
				.andExpect(jsonPath("$.result.myApplicationStatus").value("CONFIRMED"));
		detail(matchId, hostOf(matchId))
				.andExpect(jsonPath("$.result.matchStatus").value(status.name()))
				.andExpect(jsonPath("$.result.recruitmentOpen").value(false))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("MATCH_RECRUITMENT_CLOSED"))
				.andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()));
	}

	@ParameterizedTest
	@CsvSource({"RECRUITING, PT0S", "CONFIRMED, PT0S", "RECRUITING, P30D", "CONFIRMED, P30D", "COMPLETED, P30D"})
	void startedMatchDetailIsHiddenFromConfirmedParticipantsOfOtherMatches(MatchStatus status, Duration sinceStart)
			throws Exception {
		User stranger = activeUser();
		var matches = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7));
		long matchId = matches.singlesId();
		saveApplication(matchId, activeUser(), MatchApplicationStatus.CONFIRMED);
		saveApplication(matches.doublesId(), stranger, MatchApplicationStatus.CONFIRMED);
		changeStatus(matchId, status);
		startMatch(matchId, sinceStart);

		detailNotFound(matchId, stranger);
	}

	@ParameterizedTest
	@EnumSource(value = MatchApplicationStatus.class, mode = EnumSource.Mode.EXCLUDE,
			names = {"PAYMENT_REPORTED", "CONFIRMED", "EXPIRED"})
	void startedMatchDetailIsHiddenFromApplicantsWithoutASeat(MatchApplicationStatus status) throws Exception {
		User applicant = activeUser();
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).singlesId();
		saveApplication(matchId, applicant, status);
		startMatch(matchId);

		detailNotFound(matchId, applicant);
	}

	@Test
	void startedMatchDetailStaysOpenToConfirmedParticipantsWithSeatsLeft() throws Exception {
		User participant = activeUser();
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).doublesId();
		saveApplication(matchId, participant, MatchApplicationStatus.CONFIRMED);
		saveApplication(matchId, activeUser(), MatchApplicationStatus.CONFIRMED);
		startMatch(matchId);

		detail(matchId, participant)
				.andExpect(jsonPath("$.result.matchStatus").value("RECRUITING"))
				.andExpect(jsonPath("$.result.currentParticipantCount").value(3))
				.andExpect(jsonPath("$.result.capacity").value(4))
				.andExpect(jsonPath("$.result.recruitmentOpen").value(false))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("MATCH_RECRUITMENT_CLOSED"))
				.andExpect(jsonPath("$.result.myApplicationStatus").value("CONFIRMED"));
	}

	@Test
	void startedMatchDetailStaysOpenToTheHostWithoutParticipants() throws Exception {
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).singlesId();
		startMatch(matchId);

		detail(matchId, hostOf(matchId))
				.andExpect(jsonPath("$.result.matchStatus").value("RECRUITING"))
				.andExpect(jsonPath("$.result.currentParticipantCount").value(1));
	}

	@ParameterizedTest
	@EnumSource(MatchConfirmationType.class)
	void confirmedMatchDetailIsOpenToApplicantsWhoseApplicationExpired(MatchConfirmationType type) throws Exception {
		User expired = activeUser();
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).singlesId();
		saveApplication(matchId, activeUser(), MatchApplicationStatus.CONFIRMED);
		saveApplication(matchId, expired, MatchApplicationStatus.EXPIRED);
		confirmMatch(matchId, type);

		detail(matchId, expired)
				.andExpect(jsonPath("$.result.matchStatus").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("MATCH_RECRUITMENT_CLOSED"))
				.andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()));
	}

	@ParameterizedTest
	@CsvSource({"RECRUITING, PT0S", "CONFIRMED, PT0S", "COMPLETED, P30D"})
	void startedMatchDetailIsOpenToApplicantsWhoseApplicationExpired(MatchStatus status, Duration sinceStart)
			throws Exception {
		User expired = activeUser();
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).singlesId();
		saveApplication(matchId, expired, MatchApplicationStatus.EXPIRED);
		changeStatus(matchId, status);
		startMatch(matchId, sinceStart);

		detail(matchId, expired)
				.andExpect(jsonPath("$.result.matchStatus").value(status.name()))
				.andExpect(jsonPath("$.result.canApply").value(false));
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void canceledMatchDetailIsOpenToTheHostAndApplicantsItClosedOrWhoseApplicationExpired(boolean started)
			throws Exception {
		User participant = activeUser();
		User pending = activeUser();
		User expired = activeUser();
		long matchId = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7)).singlesId();
		saveApplication(matchId, participant, MatchApplicationStatus.CONFIRMED);
		saveApplication(matchId, pending, MatchApplicationStatus.PENDING);
		saveApplication(matchId, expired, MatchApplicationStatus.EXPIRED);
		cancelMatch(matchId);
		if (started) {
			startMatch(matchId);
		}

		for (User viewer : List.of(hostOf(matchId), participant, pending, expired)) {
			detail(matchId, viewer)
					.andExpect(jsonPath("$.result.matchStatus").value("CANCELED"))
					.andExpect(jsonPath("$.result.recruitmentOpen").value(false))
					.andExpect(jsonPath("$.result.canApply").value(false))
					.andExpect(jsonPath("$.result.applicationBlockReason").value("MATCH_RECRUITMENT_CLOSED"))
					.andExpect(jsonPath("$.result.myApplicationStatus").value(nullValue()));
		}
	}

	@Test
	void canceledMatchDetailStaysHiddenFromEveryoneElse() throws Exception {
		User rejected = activeUser();
		User canceledByMyself = activeUser();
		User stranger = activeUser();
		var matches = createRecruitingMatches(LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(7));
		long matchId = matches.singlesId();
		saveApplication(matchId, rejected, MatchApplicationStatus.REJECTED);
		saveApplication(matchId, canceledByMyself, MatchApplicationStatus.CANCELED);
		jdbc.update("update match_application set cancel_reason = 'CHANGE_OF_MIND' where applicant_user_id = ?",
				canceledByMyself.getId());
		saveApplication(matches.doublesId(), stranger, MatchApplicationStatus.EXPIRED);
		cancelMatch(matchId);

		for (User viewer : List.of(rejected, canceledByMyself, stranger)) {
			detailNotFound(matchId, viewer);
		}
	}

	private ResultActions detail(long matchId, User viewer) throws Exception {
		return mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer(viewer)))
				.andExpect(status().isOk());
	}

	private void detailNotFound(long matchId, User viewer) throws Exception {
		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer(viewer)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
	}

	private User hostOf(long matchId) {
		return users.findById(jdbc.queryForObject("select host_user_id from match where id = ?", Long.class, matchId))
				.orElseThrow();
	}

	private void confirmMatch(long matchId, MatchConfirmationType type) {
		jdbc.update("update match set status = 'CONFIRMED', confirmation_type = ?, confirmed_at = now() where id = ?",
				type.name(), matchId);
		entityManager.clear();
	}

	private void cancelMatch(long matchId) throws Exception {
		mvc.perform(post("/api/v1/host/matches/{matchId}/cancel", matchId)
						.header("Authorization", bearer(hostOf(matchId))).contentType(MediaType.APPLICATION_JSON)
						.content("{\"reason\":\"WEATHER\"}"))
				.andExpect(status().isOk());
		entityManager.flush();
		entityManager.clear();
	}

	private void changeStatus(long matchId, MatchStatus status) {
		jdbc.update("update match set status = ? where id = ?", status.name(), matchId);
		entityManager.clear();
	}

	private void startMatch(long matchId) {
		startMatch(matchId, Duration.ZERO);
	}

	private void startMatch(long matchId, Duration sinceStart) {
		var startsAt = clock.instant().minus(sinceStart);
		jdbc.update("""
				update court_slot set starts_at = ?, ends_at = ?
				where id = (select court_slot_id from match where id = ?)
				""", Timestamp.from(startsAt), Timestamp.from(startsAt.plus(2, ChronoUnit.HOURS)), matchId);
		jdbc.update("update match set recruitment_deadline = ? where id = ?",
				Timestamp.from(startsAt.minus(1, ChronoUnit.HOURS)), matchId);
		entityManager.clear();
	}

	private void saveApplication(long matchId, User applicant, MatchApplicationStatus status) {
		var application = EntityFixtures.matchApplication(entityManager.find(Match.class, matchId), applicant);
		entityManager.persist(application);
		entityManager.flush();
		jdbc.update("update match_application set status = ?, closed_at = case when ? then now() end where id = ?",
				status.name(), MatchApplicationStatus.CLOSED.contains(status), application.getId());
		entityManager.clear();
	}

	private void closeRecruitment(long matchId, LocalDate date) {
		jdbc.update("update match set recruitment_deadline = ? where id = ?",
				Timestamp.from(date.minusDays(8).atStartOfDay(SEOUL).toInstant()), matchId);
		entityManager.clear();
	}

	private RecruitingMatches createRecruitingMatches(LocalDate date) {
		User host = activeUser(Gender.MALE);
		Court court = EntityFixtures.court();
		entityManager.persist(court);
		var singles = createMatch(host, court, date, 10, MatchType.SINGLES, 0, 1);
		var rally = createMatch(host, court, date, 13, MatchType.RALLY, 1, 1);
		var doubles = createMatch(host, court, date, 18, MatchType.MIXED_DOUBLES, 1, 2);
		entityManager.flush();

		jdbc.update("update match set status = 'RECRUITING' where id in (?, ?, ?)",
				singles.getId(), rally.getId(), doubles.getId());
		entityManager.clear();
		return new RecruitingMatches(singles.getId(), rally.getId(), doubles.getId(), court.getId());
	}

	private Match createMatch(User host, Court court, LocalDate date, int hour, MatchType type,
			int maleRecruitCount, int femaleRecruitCount) {
		var startsAt = date.atTime(hour, 0).atZone(SEOUL).toInstant();
		var slot = EntityFixtures.courtSlot(court, host, "1", startsAt);
		entityManager.persist(slot);
		var match = Match.builder()
				.courtSlot(slot)
				.host(host)
				.matchTypes(Set.of(type))
				.maleRecruitCount(maleRecruitCount)
				.femaleRecruitCount(femaleRecruitCount)
				.minNtrp(new BigDecimal("2.5"))
				.maxNtrp(new BigDecimal("3.5"))
				.participationFee(3500)
				.recruitmentDeadline(startsAt.minus(2, ChronoUnit.HOURS))
				.build();
		entityManager.persist(match);
		return match;
	}

	private User activeUser() {
		return activeUser(Gender.FEMALE);
	}

	private User activeUser(Gender gender) {
		return users.saveAndFlush(EntityFixtures.user(entityManager, "탐색" + UUID.randomUUID().toString().substring(0, 8),
				gender));
	}

	private String bearer(User user) {
		return "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken();
	}

	private record RecruitingMatches(long singlesId, long rallyId, long doublesId, long courtId) {
	}
}
