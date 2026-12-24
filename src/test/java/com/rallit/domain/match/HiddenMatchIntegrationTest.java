package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class HiddenMatchIntegrationTest extends IntegrationTestSupport {

	private static final String MAPO = "11440";
	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private AreaRepository areas;
	@Autowired private TokenSessionService sessions;
	@Autowired private Clock clock;

	private LocalDate saturday;
	private Court court;
	private User host;

	@BeforeEach
	void setUp() {
		saturday = LocalDate.ofInstant(clock.instant(), SEOUL).with(TemporalAdjusters.next(DayOfWeek.SATURDAY));
		court = Court.builder().area(areas.findByCode(MAPO).orElseThrow()).name("숨김 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		host = member(Gender.MALE);
	}

	@Test
	void excludesHiddenMatchesFromTheListRecommendationsAndSavedRequestResults() throws Exception {
		var startsAt = startsAt("09:00");
		long visible = open(match(startsAt));
		var hidden = open(match(startsAt).hidden(true));
		var recipient = member(Gender.FEMALE);
		propose(hidden, recipient);

		for (User viewer : new User[] {member(Gender.FEMALE), recipient, host}) {
			String auth = bearer(viewer);
			mvc.perform(get("/api/v1/matches").header("Authorization", auth))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.totalElements").value(1))
					.andExpect(jsonPath("$.result.items[0].matchId").value(visible));
		}
		for (User viewer : new User[] {member(Gender.FEMALE), recipient}) {
			String auth = bearer(viewer);
			mvc.perform(get("/api/v1/matches/recommendations").header("Authorization", auth))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.totalElements").value(1))
					.andExpect(jsonPath("$.result.items[0].match.matchId").value(visible));
			searchResults(auth)
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.exactMatches.totalElements").value(1))
					.andExpect(jsonPath("$.result.exactMatches.items[0].match.matchId").value(visible))
					.andExpect(jsonPath("$.result.similarMatches.totalElements").value(0));
		}
	}

	@Test
	void showsAHiddenMatchOnlyToItsHostAndProposedMembers() throws Exception {
		var match = open(match(startsAt("09:00")).hidden(true));
		var otherMatch = open(match(startsAt("13:00")).hidden(true));
		var recipient = member(Gender.FEMALE);
		var otherRecipient = member(Gender.FEMALE);
		propose(match, recipient);
		propose(otherMatch, otherRecipient);

		detail(host, match).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.matchId").value(match))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("HOST_NOT_ALLOWED"));
		detail(recipient, match).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.matchId").value(match))
				.andExpect(jsonPath("$.result.canApply").value(false))
				.andExpect(jsonPath("$.result.applicationBlockReason").value("PROPOSAL_ONLY"));
		for (User stranger : new User[] {member(Gender.FEMALE), otherRecipient}) {
			detail(stranger, match).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		}
	}

	@ParameterizedTest
	@EnumSource(MatchProposalStatus.class)
	void keepsTheHiddenMatchVisibleToProposedMembersWhateverTheProposalStatus(MatchProposalStatus proposalStatus)
			throws Exception {
		var match = open(match(startsAt("09:00")).hidden(true));
		var recipient = member(Gender.FEMALE);
		propose(match, recipient);
		jdbc.update("update match_proposal set status = ? where match_id = ?", proposalStatus.name(), match);

		detail(recipient, match).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.applicationBlockReason").value("PROPOSAL_ONLY"));
	}

	@Test
	void blocksApplicationsToHiddenMatches() throws Exception {
		var match = open(match(startsAt("09:00")).hidden(true));
		var recipient = member(Gender.FEMALE);
		propose(match, recipient);

		apply(member(Gender.FEMALE), match).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		apply(recipient, match).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("PROPOSAL_ONLY"));
		apply(host, match).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("HOST_NOT_ALLOWED"));

		assertThat(jdbc.queryForObject("select count(*) from match_application where match_id = ?", Long.class, match))
				.isZero();
	}

	@Test
	void doesNotRevealTheStateOfAHiddenMatchToStrangers() throws Exception {
		var canceled = open(match(startsAt("09:00")).hidden(true));
		var menOnly = open(match(startsAt("13:00")).hidden(true).femaleRecruitCount(0));
		jdbc.update("update match set status = 'CANCELED', cancel_reason = 'WEATHER', canceled_at = ? where id = ?",
				Timestamp.from(clock.instant()), canceled);

		for (long match : new long[] {canceled, menOnly}) {
			apply(member(Gender.FEMALE), match).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		}
	}

	@Test
	void hidesTheMatchFromStrangersOnHostOnlyPaths() throws Exception {
		var match = open(match(startsAt("09:00")).hidden(true));
		var recipient = member(Gender.FEMALE);
		propose(match, recipient);
		var stranger = member(Gender.FEMALE);

		for (var request : hostRequests(match)) {
			mvc.perform(request.header("Authorization", bearer(stranger))).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		}
		for (var request : hostRequests(match)) {
			mvc.perform(request.header("Authorization", bearer(recipient))).andExpect(status().isForbidden());
		}
	}

	@Test
	void tellsProposedMembersWhyTheyCannotJoinBeforeAskingThemToAccept() throws Exception {
		var full = open(match(startsAt("09:00")).hidden(true));
		var closed = open(match(startsAt("13:00")).hidden(true)
				.recruitmentDeadline(clock.instant().minusSeconds(1)));
		var menOnly = open(match(startsAt("16:00")).hidden(true).femaleRecruitCount(0));
		join(full, member(Gender.FEMALE));
		var recipient = member(Gender.FEMALE);

		for (var expected : Map.of(full, "RECRUITMENT_FULL", closed, "MATCH_RECRUITMENT_CLOSED",
				menOnly, "GENDER_NOT_RECRUITED").entrySet()) {
			propose(expected.getKey(), recipient);
			detail(recipient, expected.getKey()).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.canApply").value(false))
					.andExpect(jsonPath("$.result.applicationBlockReason").value(expected.getValue()));
			apply(recipient, expected.getKey()).andExpect(jsonPath("$.code").value(expected.getValue()));
		}
	}

	@Test
	void letsProposedMembersApplyNormallyToAPublicMatch() throws Exception {
		var match = open(match(startsAt("09:00")));
		var recipient = member(Gender.FEMALE);
		propose(match, recipient);

		detail(recipient, match).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.canApply").value(true))
				.andExpect(jsonPath("$.result.applicationBlockReason").value(nullValue()));
		apply(recipient, match).andExpect(status().isCreated());
	}

	@Test
	void letsTheHostManageAHiddenMatch() throws Exception {
		var startsAt = clock.instant().plus(12, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS);
		var match = open(match(startsAt).hidden(true));

		mvc.perform(post("/api/v1/host/matches/{matchId}/extend-recruitment", match)
						.header("Authorization", bearer(host)))
				.andExpect(status().isOk());
		mvc.perform(post("/api/v1/host/matches/{matchId}/cancel", match).header("Authorization", bearer(host))
						.contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"NOT_ENOUGH_PLAYERS\"}"))
				.andExpect(status().isOk());
	}

	@Test
	void letsTheHostConfirmAHiddenMatchWithCurrentPlayers() throws Exception {
		var startsAt = clock.instant().plus(12, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS);
		var match = open(match(startsAt).hidden(true));
		join(match, member(Gender.FEMALE));

		mvc.perform(post("/api/v1/host/matches/{matchId}/confirm", match).header("Authorization", bearer(host)))
				.andExpect(status().isOk());
		entityManager.flush();

		assertThat(jdbc.queryForObject("select status from match where id = ?", String.class, match))
				.isEqualTo("CONFIRMED");
	}

	private List<MockHttpServletRequestBuilder> hostRequests(long matchId) {
		String path = "/api/v1/host/matches/" + matchId;
		return List.of(get(path + "/applications"),
				post(path + "/applications/1/accept"),
				post(path + "/applications/1/reject"),
				post(path + "/cancel").contentType(MediaType.APPLICATION_JSON)
						.content("{\"reason\": \"NOT_ENOUGH_PLAYERS\"}"),
				post(path + "/extend-recruitment"),
				post(path + "/confirm"));
	}

	private void join(long matchId, User participant) {
		var application = EntityFixtures.matchApplication(
				entityManager.getReference(Match.class, matchId), participant);
		entityManager.persist(application);
		entityManager.flush();
		jdbc.update("update match_application set status = 'CONFIRMED' where id = ?", application.getId());
	}

	private ResultActions searchResults(String auth) throws Exception {
		String created = mvc.perform(post("/api/v1/match-requests").header("Authorization", auth)
						.contentType(MediaType.APPLICATION_JSON).content("""
								{"dates": ["%s"], "areaCodes": ["%s"], "matchTypes": ["SINGLES"],
								"startTimeFrom": "08:00", "startTimeTo": "12:00",
								"minNtrp": 1.0, "maxNtrp": 4.0, "sameGenderOnly": false}
								""".formatted(saturday, MAPO)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		long requestId = ((Number) JsonPath.read(created, "$.result.request.requestId")).longValue();
		return mvc.perform(get("/api/v1/match-requests/{id}/results", requestId).header("Authorization", auth));
	}

	private ResultActions detail(User viewer, long matchId) throws Exception {
		return mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer(viewer)));
	}

	private ResultActions apply(User applicant, long matchId) throws Exception {
		return mvc.perform(post("/api/v1/matches/{matchId}/applications", matchId)
				.header("Authorization", bearer(applicant))
				.contentType(MediaType.APPLICATION_JSON).content("{\"refundPolicyAgreed\": true}"));
	}

	private Instant startsAt(String start) {
		return saturday.atTime(LocalTime.parse(start)).atZone(SEOUL).toInstant();
	}

	private Match.MatchBuilder match(Instant startsAt) {
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		return Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.SINGLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(1, ChronoUnit.HOURS));
	}

	private long open(Match.MatchBuilder builder) {
		var match = builder.build();
		entityManager.persist(match);
		entityManager.flush();
		return match.getId();
	}

	private void propose(long matchId, User recipient) {
		entityManager.persist(MatchProposal.create(entityManager.getReference(Match.class, matchId), recipient,
				"같이 쳐요", clock.instant().plus(1, ChronoUnit.DAYS)));
		entityManager.flush();
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "숨김" + UUID.randomUUID().toString().substring(0, 8), gender);
		entityManager.persist(user);
		entityManager.flush();
		return user;
	}

	private String bearer(User user) {
		entityManager.flush();
		entityManager.clear();
		return "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken();
	}
}
