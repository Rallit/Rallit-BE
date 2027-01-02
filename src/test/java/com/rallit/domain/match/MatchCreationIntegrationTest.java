package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class MatchCreationIntegrationTest extends IntegrationTestSupport {

	@Autowired private MockMvc mvc;
	@Autowired private ObjectMapper json;
	@Autowired private TokenSessionService sessions;
	@Autowired private UserRepository users;
	@Autowired private CourtRepository courts;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@MockitoBean private Clock clock;
	@MockitoSpyBean private MatchRepository matchRepository;

	private final List<Long> userIds = new ArrayList<>();
	private final List<Long> courtIds = new ArrayList<>();
	private final AtomicReference<Instant> now = new AtomicReference<>();
	private LocalDate date;

	@BeforeEach
	void setUp() {
		now.set(Instant.now());
		when(clock.instant()).thenAnswer(call -> now.get());
		date = LocalDate.ofInstant(clock.instant(), TimeConfig.SERVICE_ZONE).plusDays(3);
	}

	@AfterEach
	void tearDown() {
		for (Long courtId : courtIds) {
			for (String table : List.of("notification", "match_application")) {
				jdbc.update("DELETE FROM " + table + """
						 WHERE match_id IN (
						    SELECT m.id FROM match m JOIN court_slot s ON s.id = m.court_slot_id WHERE s.court_id = ?)
						""", courtId);
			}
			jdbc.update("DELETE FROM match WHERE court_slot_id IN (SELECT id FROM court_slot WHERE court_id = ?)", courtId);
			jdbc.update("DELETE FROM court_slot WHERE court_id = ?", courtId);
			jdbc.update("DELETE FROM court WHERE id = ?", courtId);
		}
		for (Long userId : userIds) {
			jdbc.update("DELETE FROM users WHERE id = ?", userId);
		}
	}

	@Test
	void opensARecruitingMatchThatOthersCanFindAndApplyTo() throws Exception {
		Member host = member(Gender.MALE);
		long courtId = court();

		var request = body(courtId, "14:00", "16:00", recruitment -> { });
		reservation(request).put("courtNumber", " 3 ");
		var created = create(host, request)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.code").value("COMMON201"))
				.andExpect(jsonPath("$.result.matchStatus").value("RECRUITING"))
				.andExpect(jsonPath("$.result.courtId").value(courtId))
				.andExpect(jsonPath("$.result.startsAt").value(date + "T05:00:00Z"))
				.andExpect(jsonPath("$.result.endsAt").value(date + "T07:00:00Z"))
				.andExpect(jsonPath("$.result.recruitmentDeadline").value(date + "T03:00:00Z"))
				.andExpect(jsonPath("$.result.evidenceReviewStatus").doesNotExist())
				.andExpect(jsonPath("$.result.evidenceVerified").doesNotExist())
				.andExpect(jsonPath("$.result.createdAt").isString())
				.andReturn().getResponse();
		long matchId = json.readTree(created.getContentAsString()).path("result").path("matchId").asLong();
		assertThat(created.getHeader("Location")).isEqualTo("/api/v1/matches/" + matchId);

		assertThat(jdbc.queryForMap("""
				SELECT s.court_number, s.registrant_user_id, m.status, m.host_user_id, m.participation_fee,
				    m.male_recruit_count, m.female_recruit_count
				FROM match m JOIN court_slot s ON s.id = m.court_slot_id WHERE m.id = ?
				""", matchId)).containsEntry("court_number", "3")
				.containsEntry("registrant_user_id", host.id()).containsEntry("status", "RECRUITING")
				.containsEntry("host_user_id", host.id()).containsEntry("participation_fee", 10000)
				.containsEntry("male_recruit_count", 1).containsEntry("female_recruit_count", 2);
		assertThat(jdbc.queryForList("SELECT age_group FROM match_preferred_age_group WHERE match_id = ?", String.class,
				matchId)).containsExactlyInAnyOrder("TWENTIES", "THIRTIES");

		Member applicant = member(Gender.FEMALE);
		mvc.perform(get("/api/v1/matches").header("Authorization", applicant.bearer()).param("dates", date.toString())
						.param("applicableOnly", "true"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[?(@.matchId == " + matchId + ")].capacity").value(4));
		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", applicant.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.canApply").value(true))
				.andExpect(jsonPath("$.result.capacity").value(4));
		apply(applicant, matchId).andExpect(status().isCreated());
		hostApplications(host, matchId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.match.evidence").doesNotExist())
				.andExpect(jsonPath("$.result.pendingApplications.length()").value(1));
	}

	@ParameterizedTest
	@CsvSource(value = {"true, true", "false, false", "null, false"}, nullValues = "null")
	void opensARankedMatchOnlyWhenRequested(Boolean ranked, boolean expected) throws Exception {
		Member host = member(Gender.MALE);
		var request = body(court(), "14:00", "16:00", recruitment -> { });
		if (ranked != null) {
			request.put("ranked", ranked);
		}

		long matchId = matchId(create(host, request));

		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", host.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.ranked").value(expected));
	}

	@Test
	void opensASameGenderDoublesMatchEndingAtMidnight() throws Exception {
		Member host = member(Gender.FEMALE);
		long courtId = court();

		create(host, body(courtId, "22:00", "24:00", recruitment -> {
			recruitment.put("matchTypes", List.of("DOUBLES"));
			recruitment.put("sameGenderOnly", true);
			recruitment.put("maleRecruitCount", 0);
			recruitment.put("femaleRecruitCount", 3);
		}))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.result.endsAt").value(date + "T15:00:00Z"));
	}

	@Test
	void rejectsInvalidReservationsAndRecruitmentConditionsWithoutSavingAnything() throws Exception {
		Member host = member(Gender.MALE);
		long courtId = court();
		Map<String, Consumer<Map<String, Object>>> commonErrors = Map.of(
				"빈 코트 번호", reservation -> reservation.put("courtNumber", "  "),
				"긴 코트 번호", reservation -> reservation.put("courtNumber", "1".repeat(21)),
				"잘못된 시각", reservation -> reservation.put("startTime", "24:00"));
		for (var invalid : commonErrors.entrySet()) {
			var body = body(courtId, "14:00", "16:00", recruitment -> { });
			invalid.getValue().accept(reservation(body));
			create(host, body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
		}
		Map<String, Consumer<Map<String, Object>>> recruitmentErrors = Map.of(
				"최소 금액보다 적은 참가비", recruitment -> recruitment.put("participationFee", 999),
				"최대 금액보다 많은 참가비", recruitment -> recruitment.put("participationFee", 1_000_001),
				"음수 인원", recruitment -> recruitment.put("maleRecruitCount", -1),
				"경기 방식 없음", recruitment -> recruitment.put("matchTypes", List.of()));
		for (var invalid : recruitmentErrors.entrySet()) {
			create(host, body(courtId, "14:00", "16:00", invalid.getValue()))
					.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
		}

		create(host, body(courtId, "16:00", "14:00", recruitment -> { }))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MATCH_INVALID_SCHEDULE"));
		create(host, body(courtId, "14:30", "16:00", recruitment -> { }))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MATCH_TIME_NOT_ON_THE_HOUR"));
		var past = body(courtId, "14:00", "16:00", recruitment -> { });
		reservation(past).put("date", LocalDate.ofInstant(clock.instant(), TimeConfig.SERVICE_ZONE).minusDays(1).toString());
		create(host, past).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MATCH_START_TOO_SOON"));
		var tooFar = body(courtId, "14:00", "16:00", recruitment -> { });
		reservation(tooFar).put("date", LocalDate.ofInstant(clock.instant(), TimeConfig.SERVICE_ZONE).plusDays(15).toString());
		create(host, tooFar).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_RESERVATION_DATE_OUT_OF_RANGE"));
		create(host, body(courtId, "14:00", "16:00", recruitment -> {
			recruitment.put("maleRecruitCount", 3);
			recruitment.put("femaleRecruitCount", 3);
		})).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MATCH_INVALID_RECRUIT_COUNT"));
		create(host, body(courtId, "14:00", "16:00", recruitment -> recruitment.put("sameGenderOnly", true)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MATCH_SAME_GENDER_CONFLICT"));
		create(host, body(courtId, "14:00", "16:00",
				recruitment -> recruitment.put("femaleRecruitCount", 0)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MATCH_TYPE_GENDER_CONFLICT"));
		create(host, body(courtId, "14:00", "16:00", recruitment -> recruitment.put("maxNtrp", 4.5)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_INVALID_RECRUITMENT_NTRP"));
		create(host, body(courtId, "14:00", "16:00", recruitment -> {
			recruitment.put("minNtrp", 3.5);
			recruitment.put("maxNtrp", 3.0);
		})).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MATCH_INVALID_RECRUITMENT_NTRP"));
		create(host, body(Long.MAX_VALUE, "14:00", "16:00", recruitment -> { }))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COURT_NOT_FOUND"));

		assertThat(jdbc.queryForObject("SELECT count(*) FROM court_slot WHERE court_id = ?", Long.class, courtId)).isZero();
	}

	@Test
	void opensMatchesWhoseReservationsOverlapOnTheSameCourtNumber() throws Exception {
		long courtId = court();
		create(member(Gender.MALE), body(courtId, "14:00", "16:00", recruitment -> { })).andExpect(status().isCreated());

		create(member(Gender.MALE), body(courtId, "15:00", "17:00", recruitment -> { })).andExpect(status().isCreated());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM court_slot WHERE court_id = ?", Long.class, courtId))
				.isEqualTo(2L);
	}

	@Test
	void blocksTheSameHostFromOpeningOverlappingMatchesOnTheSameCourtNumber() throws Exception {
		Member host = member(Gender.MALE);
		long courtId = court();
		long first = matchId(create(host, body(courtId, "14:00", "16:00", recruitment -> { })));

		var duplicated = body(courtId, "14:00", "16:00", recruitment -> { });
		reservation(duplicated).put("courtNumber", " 3 ");
		create(host, duplicated).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MATCH_DUPLICATED"));
		create(host, body(courtId, "15:00", "17:00", recruitment -> { }))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MATCH_DUPLICATED"));
		create(host, body(courtId, "16:00", "18:00", recruitment -> { })).andExpect(status().isCreated());
		var otherNumber = body(courtId, "14:00", "16:00", recruitment -> { });
		reservation(otherNumber).put("courtNumber", "4");
		create(host, otherNumber).andExpect(status().isCreated());
		jdbc.update("UPDATE match SET status = 'CANCELED' WHERE id = ?", first);
		create(host, body(courtId, "14:00", "16:00", recruitment -> { })).andExpect(status().isCreated());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM court_slot WHERE court_id = ?", Long.class, courtId))
				.isEqualTo(4L);
	}

	@Test
	void acceptsOnlyOneOfConcurrentDuplicateRequestsFromTheSameHost() throws Exception {
		Member host = member(Gender.MALE);
		long courtId = court();
		int rounds = 5;
		var executor = Executors.newFixedThreadPool(2);
		try {
			for (int hour = 6; hour < 6 + rounds; hour++) {
				var start = "%02d:00".formatted(hour);
				var end = "%02d:00".formatted(hour + 1);
				var barrier = new CyclicBarrier(2);
				var calls = new ArrayList<Callable<Integer>>();
				for (int request = 0; request < 2; request++) {
					calls.add(() -> {
						barrier.await();
						return create(host, body(courtId, start, end, recruitment -> { }))
								.andReturn().getResponse().getStatus();
					});
				}
				var statuses = new ArrayList<Integer>();
				for (var result : executor.invokeAll(calls, 30, TimeUnit.SECONDS)) {
					statuses.add(result.get());
				}
				assertThat(statuses).as("reservation %s-%s", start, end).containsExactlyInAnyOrder(201, 409);
			}
		} finally {
			executor.shutdownNow();
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM court_slot WHERE court_id = ?", Long.class, courtId))
				.isEqualTo((long) rounds);
	}

	@Test
	void rollsBackTheReservationWhenTheMatchCannotBeSaved() throws Exception {
		Member host = member(Gender.MALE);
		long courtId = court();
		doThrow(new IllegalStateException("match insert failed")).when(matchRepository).saveAndFlush(any());

		create(host, body(courtId, "14:00", "16:00", recruitment -> { }))
				.andExpect(status().isInternalServerError());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM court_slot WHERE court_id = ?", Long.class, courtId)).isZero();
	}

	@Test
	void requiresAnAuthenticatedOnboardedHost() throws Exception {
		long courtId = court();
		mvc.perform(post("/api/v1/matches").contentType(MediaType.APPLICATION_JSON)
						.content(json.writeValueAsString(body(courtId, "14:00", "16:00", recruitment -> { }))))
				.andExpect(status().isUnauthorized());
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		var onboarding = users.saveAndFlush(User.signUp("대기" + suffix, "host-" + suffix + "@example.test"));
		userIds.add(onboarding.getId());
		var waiting = new Member(onboarding.getId(), bearer(onboarding.getId(), LoginTarget.SERVICE));

		create(waiting, body(courtId, "14:00", "16:00", recruitment -> { }))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("MATCH_ONBOARDING_REQUIRED"))
				.andExpect(jsonPath("$.message").value("온보딩을 완료해야 매치를 개설할 수 있습니다."));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM court_slot WHERE court_id = ?", Long.class, courtId)).isZero();
	}

	private Map<String, Object> body(long courtId, String start, String end,
			Consumer<Map<String, Object>> recruitmentChanges) {
		var reservation = new LinkedHashMap<String, Object>();
		reservation.put("courtId", courtId);
		reservation.put("courtNumber", "3");
		reservation.put("date", date.toString());
		reservation.put("startTime", start);
		reservation.put("endTime", end);
		var recruitment = new LinkedHashMap<String, Object>();
		recruitment.put("matchTypes", List.of("MIXED_DOUBLES"));
		recruitment.put("sameGenderOnly", false);
		recruitment.put("maleRecruitCount", 1);
		recruitment.put("femaleRecruitCount", 2);
		recruitment.put("minNtrp", 2.5);
		recruitment.put("maxNtrp", 4.0);
		recruitment.put("preferredAgeGroups", List.of("TWENTIES", "THIRTIES"));
		recruitment.put("participationFee", 10000);
		recruitmentChanges.accept(recruitment);
		var body = new LinkedHashMap<String, Object>();
		body.put("reservation", reservation);
		body.put("recruitment", recruitment);
		return body;
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> reservation(Map<String, Object> body) {
		return (Map<String, Object>) body.get("reservation");
	}

	private ResultActions create(Member host, Map<String, Object> body) throws Exception {
		return mvc.perform(post("/api/v1/matches").header("Authorization", host.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
	}

	private long matchId(ResultActions created) throws Exception {
		var response = created.andExpect(status().isCreated()).andExpect(header().exists("Location"))
				.andReturn().getResponse().getContentAsString();
		return json.readTree(response).path("result").path("matchId").asLong();
	}

	private ResultActions apply(Member applicant, long matchId) throws Exception {
		return mvc.perform(post("/api/v1/matches/{matchId}/applications", matchId)
				.header("Authorization", applicant.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"refundPolicyAgreed\":true}"));
	}

	private ResultActions hostApplications(Member host, long matchId) throws Exception {
		return mvc.perform(get("/api/v1/host/matches/{matchId}/applications", matchId)
				.header("Authorization", host.bearer()));
	}

	private long court() {
		Court court = courts.save(EntityFixtures.court());
		courtIds.add(court.getId());
		return court.getId();
	}

	private Member member(Gender gender) {
		var user = users.save(EntityFixtures.user(entityManager, "개설" + UUID.randomUUID().toString().substring(0, 8),
				gender));
		userIds.add(user.getId());
		return new Member(user.getId(), bearer(user.getId(), LoginTarget.SERVICE));
	}

	private String bearer(long userId, LoginTarget target) {
		return "Bearer " + sessions.login(userId, target).accessToken();
	}

	private record Member(long id, String bearer) {
	}
}
