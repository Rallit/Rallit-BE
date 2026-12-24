package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class MatchProposalIntegrationTest extends IntegrationTestSupport {

	private static final String MAPO = "11440";

	@Autowired private MockMvc mvc;
	@Autowired private JsonMapper json;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private AreaRepository areas;
	@Autowired private TokenSessionService sessions;
	@MockitoBean private Clock clock;

	private final AtomicReference<Instant> now = new AtomicReference<>();
	private Instant startsAt;
	private Court court;
	private User host;
	private User recipient;

	@BeforeEach
	void setUp() {
		now.set(Instant.now().truncatedTo(ChronoUnit.HOURS));
		when(clock.instant()).thenAnswer(call -> now.get());
		startsAt = now.get().plus(5, ChronoUnit.DAYS);
		court = Court.builder().area(areas.findByCode(MAPO).orElseThrow()).name("제안 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		host = member(Gender.MALE);
		recipient = member(Gender.FEMALE);
	}

	@Test
	void proposesAMatchIHost() throws Exception {
		long matchId = open(match());

		propose(host, recipient, matchId, " 캔볼 포함입니다 ")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.code").value("COMMON201"))
				.andExpect(jsonPath("$.result.proposalId").isNumber())
				.andExpect(jsonPath("$.result.matchId").value(matchId))
				.andExpect(jsonPath("$.result.proposalStatus").value("PENDING"))
				.andExpect(jsonPath("$.result.replyDueAt").value(now.get().plus(24, ChronoUnit.HOURS).toString()));

		assertThat(jdbc.queryForMap("select * from match_proposal where match_id = ?", matchId))
				.containsEntry("recipient_user_id", recipient.getId())
				.containsEntry("message", "캔볼 포함입니다")
				.containsEntry("status", "PENDING");
		assertThat(jdbc.queryForMap("select hidden, ranked from match where id = ?", matchId))
				.containsEntry("hidden", false).containsEntry("ranked", false);
	}

	@ParameterizedTest
	@CsvSource({"26, 24", "25, 24", "24, 23", "2, 1"})
	void setsTheReplyDeadlineToTheEarlierOf24HoursAndOneHourBeforeTheMatch(int hoursToStart, int hoursToReply)
			throws Exception {
		startsAt = now.get().plus(hoursToStart, ChronoUnit.HOURS);

		propose(host, recipient, open(match()), null).andExpect(status().isCreated())
				.andExpect(jsonPath("$.result.replyDueAt").value(now.get().plus(hoursToReply, ChronoUnit.HOURS).toString()));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "   "})
	void doesNotStoreABlankMessage(String message) throws Exception {
		long matchId = open(match());

		propose(host, recipient, matchId, message).andExpect(status().isCreated());

		assertThat(jdbc.queryForObject("select message from match_proposal where match_id = ?", String.class, matchId))
				.isNull();
	}

	@Test
	void createsAHiddenMatchFromNewInput() throws Exception {
		String created = proposeNew(host, recipient, newMatch -> newMatch.put("ranked", true))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.result.proposalStatus").value("PENDING"))
				.andReturn().getResponse().getContentAsString();
		long matchId = ((Number) JsonPath.read(created, "$.result.matchId")).longValue();

		assertThat(jdbc.queryForMap("select * from match where id = ?", matchId))
				.containsEntry("host_user_id", host.getId()).containsEntry("status", "RECRUITING")
				.containsEntry("hidden", true).containsEntry("ranked", true)
				.containsEntry("male_recruit_count", 0).containsEntry("female_recruit_count", 1)
				.containsEntry("same_gender_only", false).containsEntry("participation_fee", 10000)
				.containsEntry("min_ntrp", null).containsEntry("max_ntrp", null);
		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer(recipient)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.applicationBlockReason").value("PROPOSAL_ONLY"));
		mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", bearer(member(Gender.FEMALE))))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/host/matches").header("Authorization", bearer(host)))
				.andExpect(jsonPath("$.result.items[0].match.matchId").value(matchId))
				.andExpect(jsonPath("$.result.items[0].hidden").value(true));
	}

	@Test
	void marksANewMatchAsSameGenderOnlyWhenItRecruitsOnlyTheHostGender() throws Exception {
		var man = member(Gender.MALE);
		String created = proposeNew(host, man, newMatch -> {
			newMatch.put("matchTypes", List.of("DOUBLES"));
			newMatch.put("maleRecruitCount", 3);
			newMatch.put("femaleRecruitCount", 0);
		}).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

		mvc.perform(get("/api/v1/matches/{matchId}", (Object) JsonPath.read(created, "$.result.matchId"))
						.header("Authorization", bearer(man)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.sameGenderOnly").value(true))
				.andExpect(jsonPath("$.result.hostGender").value("MALE"))
				.andExpect(jsonPath("$.result.capacity").value(4));
	}

	@Test
	void validatesNewInputLikeMatchCreation() throws Exception {
		Map<String, Consumer<Map<String, Object>>> invalid = Map.of(
				"MATCH_TIME_NOT_ON_THE_HOUR", newMatch -> reservation(newMatch).put("startTime", "14:30"),
				"MATCH_INVALID_SCHEDULE", newMatch -> reservation(newMatch).put("endTime", "13:00"),
				"MATCH_RESERVATION_DATE_OUT_OF_RANGE", newMatch -> reservation(newMatch).put("date",
						LocalDate.ofInstant(now.get(), TimeConfig.SERVICE_ZONE).plusDays(15).toString()),
				"MATCH_INVALID_RECRUIT_COUNT", newMatch -> newMatch.put("femaleRecruitCount", 0),
				"MATCH_TYPE_GENDER_CONFLICT", newMatch -> {
					newMatch.put("matchTypes", List.of("MIXED_DOUBLES"));
					newMatch.put("maleRecruitCount", 3);
					newMatch.put("femaleRecruitCount", 0);
				},
				"COMMON400", newMatch -> newMatch.put("participationFee", -1));
		for (var each : invalid.entrySet()) {
			proposeNew(host, recipient, each.getValue()).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value(each.getKey()));
		}
		proposeNew(host, recipient, newMatch -> reservation(newMatch).put("courtId", Long.MAX_VALUE))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COURT_NOT_FOUND"));
	}

	@Test
	void requiresExactlyOneMatchSource() throws Exception {
		long matchId = open(match());
		var both = request(recipient, newMatch -> { });
		both.put("matchId", matchId);
		var neither = request(recipient, newMatch -> { });
		neither.remove("newMatch");

		for (var body : List.of(both, neither)) {
			propose(host, body).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("PROPOSAL_MATCH_REQUIRED"));
		}
		propose(host, recipient, matchId, "가".repeat(101)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
		propose(host, recipient, matchId, "가".repeat(100)).andExpect(status().isCreated());
	}

	@Test
	void rejectsMembersWhoCannotReceiveProposals() throws Exception {
		long matchId = open(match());
		var disabled = member(Gender.FEMALE);
		jdbc.update("update users set proposal_enabled = false where id = ?", disabled.getId());
		var withoutTimeSlots = member(Gender.FEMALE);
		jdbc.update("delete from user_preferred_time_slot where user_id = ?", withoutTimeSlots.getId());
		var onboarding = User.signUp("온보딩" + UUID.randomUUID().toString().substring(0, 8), UUID.randomUUID() + "@example.test");
		entityManager.persist(onboarding);

		for (User unavailable : List.of(disabled, withoutTimeSlots)) {
			propose(host, unavailable, matchId, null).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("RECIPIENT_NOT_ACCEPTING_PROPOSALS"));
		}
		propose(host, onboarding, matchId, null).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
		propose(host, host, matchId, null).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PROPOSAL_TO_SELF"));
		propose(onboarding, recipient, matchId, null).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("MATCH_ONBOARDING_REQUIRED"));
	}

	@Test
	void allowsAHostWhoDoesNotReceiveProposalsToSendOne() throws Exception {
		jdbc.update("update users set proposal_enabled = false where id = ?", host.getId());
		jdbc.update("delete from user_preferred_time_slot where user_id = ?", host.getId());

		propose(host, recipient, open(match()), null).andExpect(status().isCreated());
	}

	@Test
	void proposesOnlyMyOwnRecruitingMatches() throws Exception {
		var other = member(Gender.MALE);
		for (long notMine : new long[] {open(match(other)), open(match(other).hidden(true)), Long.MAX_VALUE}) {
			propose(host, recipient, notMine, null).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		}
		long confirmed = open(match());
		jdbc.update("update match set status = 'CONFIRMED' where id = ?", confirmed);
		propose(host, recipient, confirmed, null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));
		long closed = open(match());
		now.set(startsAt.minus(1, ChronoUnit.HOURS));
		propose(host, recipient, closed, null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_RECRUITMENT_CLOSED"));
	}

	@Test
	void requiresASeatForTheRecipientGender() throws Exception {
		propose(host, recipient, open(match().femaleRecruitCount(0)), null).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("GENDER_NOT_RECRUITED"));
		propose(host, recipient, open(match().sameGenderOnly(true)), null).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("GENDER_NOT_RECRUITED"));

		long matchId = open(match());
		participate(matchId, member(Gender.FEMALE), MatchApplicationStatus.CONFIRMED);
		propose(host, recipient, matchId, null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RECRUITMENT_FULL"));
		propose(host, member(Gender.MALE), matchId, null).andExpect(status().isCreated());
	}

	@Test
	void allowsMoreWaitingProposalsThanSeats() throws Exception {
		long matchId = open(match());

		propose(host, recipient, matchId, null).andExpect(status().isCreated());
		propose(host, member(Gender.FEMALE), matchId, null).andExpect(status().isCreated());
	}

	@ParameterizedTest
	@CsvSource({"PENDING, 409", "PAYMENT_PENDING, 409", "CONFIRMED, 409", "REJECTED, 201", "CANCELED, 201", "EXPIRED, 201"})
	void skipsMembersWhoAlreadyAppliedOrParticipate(MatchApplicationStatus applicationStatus, int expected) throws Exception {
		long matchId = open(match().femaleRecruitCount(2));
		participate(matchId, recipient, applicationStatus);

		var result = propose(host, recipient, matchId, null).andExpect(status().is(expected));

		if (expected == 409) {
			result.andExpect(jsonPath("$.code").value("RECIPIENT_ALREADY_APPLIED"));
		}
	}

	@ParameterizedTest
	@CsvSource({"PENDING, PROPOSAL_DUPLICATED", "REJECTED, PROPOSAL_REJECTED"})
	void blocksAnotherProposalWhileTheLastOneIsWaitingOrRejected(String last, String code) throws Exception {
		long matchId = open(match());
		propose(host, recipient, matchId, null).andExpect(status().isCreated());
		setStatus(matchId, last);

		propose(host, recipient, matchId, null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value(code));
	}

	@Test
	void proposesAgainToAMemberWhoAcceptedOnlyAfterTheyLeft() throws Exception {
		long matchId = open(match());
		propose(host, recipient, matchId, "첫 제안").andExpect(status().isCreated());
		setStatus(matchId, "ACCEPTED");
		participate(matchId, recipient, MatchApplicationStatus.PAYMENT_PENDING);
		propose(host, recipient, matchId, "다시").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RECIPIENT_ALREADY_APPLIED"));

		jdbc.update("update match_application set status = 'CANCELED' where match_id = ?", matchId);
		propose(host, recipient, matchId, "다시").andExpect(status().isCreated());

		assertThat(jdbc.queryForList("select status || ' ' || message from match_proposal where match_id = ? order by id",
				String.class, matchId)).containsExactly("EXPIRED 첫 제안", "PENDING 다시");
	}

	@Test
	void allowsAnotherProposalOnceTheReplyDeadlinePassed() throws Exception {
		long matchId = open(match());
		propose(host, recipient, matchId, "첫 제안").andExpect(status().isCreated());

		now.updateAndGet(time -> time.plus(24, ChronoUnit.HOURS).minusMillis(1));
		propose(host, recipient, matchId, "다시").andExpect(status().isConflict());
		now.updateAndGet(time -> time.plusMillis(1));
		propose(host, recipient, matchId, "다시").andExpect(status().isCreated());

		assertThat(jdbc.queryForList("select status || ' ' || message from match_proposal where match_id = ? order by id",
				String.class, matchId)).containsExactly("EXPIRED 첫 제안", "PENDING 다시");
	}

	@Test
	void neverProposesAgainToAMemberWhoRejectedEvenAfterTheDeadline() throws Exception {
		long matchId = open(match());
		propose(host, recipient, matchId, null).andExpect(status().isCreated());
		setStatus(matchId, "REJECTED");
		now.updateAndGet(time -> time.plus(25, ChronoUnit.HOURS));

		propose(host, recipient, matchId, null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PROPOSAL_REJECTED"));
	}

	@Test
	void replacesAnAbandonedHiddenMatchOnlyWhenItOverlapsTheNewOne() throws Exception {
		long abandoned = newMatchId(proposeNew(host, recipient, newMatch -> { }));
		long otherCourt = newMatchId(proposeNew(host, recipient, newMatch -> reservation(newMatch).put("courtNumber", "4")));
		proposeNew(host, member(Gender.FEMALE), newMatch -> { }).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_DUPLICATED"));

		now.updateAndGet(time -> time.plus(24, ChronoUnit.HOURS));
		long replaced = newMatchId(proposeNew(host, member(Gender.FEMALE), newMatch -> { }));

		assertThat(matchStatus(abandoned)).isEqualTo("CANCELED NOT_ENOUGH_PLAYERS");
		assertThat(proposalStatus(abandoned)).isEqualTo("EXPIRED");
		assertThat(matchStatus(otherCourt)).isEqualTo("RECRUITING");
		assertThat(matchStatus(replaced)).isEqualTo("RECRUITING");
	}

	@Test
	void keepsAHiddenMatchWhileARejectionCanStillBeUndone() throws Exception {
		long hidden = newMatchId(proposeNew(host, recipient, newMatch -> { }));
		setStatus(hidden, "REJECTED");

		openPublic(host).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MATCH_DUPLICATED"));
		assertThat(matchStatus(hidden)).isEqualTo("RECRUITING");

		now.updateAndGet(time -> time.plus(24, ChronoUnit.HOURS));
		openPublic(host).andExpect(status().isCreated());
		assertThat(matchStatus(hidden)).isEqualTo("CANCELED NOT_ENOUGH_PLAYERS");
		assertThat(proposalStatus(hidden)).isEqualTo("REJECTED");
	}

	@ParameterizedTest
	@EnumSource(value = MatchApplicationStatus.class, names = {"PAYMENT_PENDING", "CONFIRMED"})
	void keepsAHiddenMatchThatHasParticipants(MatchApplicationStatus applicationStatus) throws Exception {
		long hidden = newMatchId(proposeNew(host, recipient, newMatch -> { }));
		setStatus(hidden, "ACCEPTED");
		participate(hidden, recipient, applicationStatus);
		now.updateAndGet(time -> time.plus(24, ChronoUnit.HOURS));

		openPublic(host).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MATCH_DUPLICATED"));

		assertThat(matchStatus(hidden)).isEqualTo("RECRUITING");
	}

	@Test
	void keepsAnAbandonedHiddenMatchForProposingAgain() throws Exception {
		long hidden = newMatchId(proposeNew(host, recipient, newMatch -> { }));
		now.updateAndGet(time -> time.plus(24, ChronoUnit.HOURS));

		propose(host, member(Gender.FEMALE), hidden, null).andExpect(status().isCreated());
		propose(host, recipient, hidden, null).andExpect(status().isCreated());

		assertThat(matchStatus(hidden)).isEqualTo("RECRUITING");
	}

	@Test
	void expiresWaitingProposalsWhenTheHostCancelsTheMatch() throws Exception {
		long matchId = open(match());
		propose(host, recipient, matchId, null).andExpect(status().isCreated());
		var rejected = member(Gender.FEMALE);
		propose(host, rejected, matchId, null).andExpect(status().isCreated());
		jdbc.update("update match_proposal set status = 'REJECTED', responded_at = created_at where recipient_user_id = ?",
				rejected.getId());
		now.updateAndGet(time -> time.plus(1, ChronoUnit.HOURS));

		mvc.perform(post("/api/v1/host/matches/{matchId}/cancel", matchId).header("Authorization", bearer(host))
						.contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"WEATHER\"}"))
				.andExpect(status().isOk());

		entityManager.flush();
		assertThat(jdbc.queryForObject("select status from match_proposal where recipient_user_id = ?", String.class,
				recipient.getId())).isEqualTo("EXPIRED");
		assertThat(jdbc.queryForObject("select reply_due_at from match_proposal where recipient_user_id = ?",
				Timestamp.class, recipient.getId()).toInstant()).isEqualTo(now.get());
		assertThat(jdbc.queryForObject("select status from match_proposal where recipient_user_id = ?", String.class,
				rejected.getId())).isEqualTo("REJECTED");
	}

	@Test
	void expiresWaitingProposalsWhenTheHostConfirmsWithCurrentPlayers() throws Exception {
		startsAt = now.get().plus(12, ChronoUnit.HOURS);
		long matchId = open(match());
		participate(matchId, member(Gender.MALE), MatchApplicationStatus.CONFIRMED);
		propose(host, recipient, matchId, null).andExpect(status().isCreated());

		mvc.perform(post("/api/v1/host/matches/{matchId}/confirm", matchId).header("Authorization", bearer(host)))
				.andExpect(status().isOk());

		assertThat(proposalStatus(matchId)).isEqualTo("EXPIRED");
	}

	@Test
	void rejectsAProposalAndUndoesItUntilTheDeadline() throws Exception {
		long matchId = open(match());
		long proposalId = proposalId(propose(host, recipient, matchId, null));
		Instant replyDueAt = now.get().plus(24, ChronoUnit.HOURS);
		now.updateAndGet(time -> time.plus(1, ChronoUnit.HOURS));

		reject(recipient, proposalId).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.proposalId").value(proposalId))
				.andExpect(jsonPath("$.result.matchId").value(matchId))
				.andExpect(jsonPath("$.result.proposalStatus").value("REJECTED"))
				.andExpect(jsonPath("$.result.replyDueAt").value(replyDueAt.toString()));
		assertThat(respondedAt(proposalId)).isEqualTo(now.get());
		reject(recipient, proposalId).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PROPOSAL_NOT_PENDING"));

		now.set(replyDueAt.minusMillis(1));
		cancelRejection(recipient, proposalId).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.proposalStatus").value("PENDING"))
				.andExpect(jsonPath("$.result.replyDueAt").value(replyDueAt.toString()));
		assertThat(respondedAt(proposalId)).isNull();
		cancelRejection(recipient, proposalId).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PROPOSAL_NOT_REJECTED"));

		reject(recipient, proposalId).andExpect(status().isOk());
		now.set(replyDueAt);
		cancelRejection(recipient, proposalId).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PROPOSAL_EXPIRED"));
		assertThat(proposalStatus(matchId)).isEqualTo("REJECTED");
	}

	@Test
	void rejectsOnlyWaitingProposals() throws Exception {
		long accepted = proposalId(propose(host, recipient, open(match()), null));
		jdbc.update("update match_proposal set status = 'ACCEPTED' where id = ?", accepted);
		long expired = proposalId(propose(host, recipient, open(match()), null));
		now.updateAndGet(time -> time.plus(24, ChronoUnit.HOURS));

		reject(recipient, accepted).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PROPOSAL_NOT_PENDING"));
		reject(recipient, expired).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PROPOSAL_EXPIRED"));
	}

	@Test
	void repliesOnlyToProposalsIReceived() throws Exception {
		long proposalId = proposalId(propose(host, recipient, open(match()), null));

		for (User other : List.of(host, member(Gender.FEMALE))) {
			reject(other, proposalId).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("PROPOSAL_NOT_FOUND"));
			cancelRejection(other, proposalId).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("PROPOSAL_NOT_FOUND"));
		}
		reject(recipient, Long.MAX_VALUE).andExpect(status().isNotFound());
	}

	@Test
	void undoesARejectionOnlyWhileTheMatchIsRecruiting() throws Exception {
		long canceled = open(match());
		long confirmed = open(match());
		long closed = open(match().recruitmentDeadline(now.get().plus(1, ChronoUnit.HOURS)));
		var codes = Map.of(canceled, "MATCH_NOT_RECRUITING", confirmed, "MATCH_NOT_RECRUITING",
				closed, "MATCH_RECRUITMENT_CLOSED");
		var proposalIds = new LinkedHashMap<Long, Long>();
		for (long matchId : codes.keySet()) {
			long proposalId = proposalId(propose(host, recipient, matchId, null));
			reject(recipient, proposalId).andExpect(status().isOk());
			proposalIds.put(matchId, proposalId);
		}
		entityManager.flush();
		jdbc.update("update match set status = 'CANCELED' where id = ?", canceled);
		jdbc.update("update match set status = 'CONFIRMED' where id = ?", confirmed);
		now.updateAndGet(time -> time.plus(1, ChronoUnit.HOURS));

		for (var expected : codes.entrySet()) {
			cancelRejection(recipient, proposalIds.get(expected.getKey())).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value(expected.getValue()));
		}
	}

	@Test
	void requiresAuthentication() throws Exception {
		for (String path : List.of("/api/v1/proposals", "/api/v1/proposals/1/reject", "/api/v1/proposals/1/cancel-rejection")) {
			mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
					.andExpect(status().isUnauthorized());
		}
	}

	private ResultActions propose(User sender, User to, long matchId, String message) throws Exception {
		var body = new LinkedHashMap<String, Object>();
		body.put("recipientUserId", to.getId());
		body.put("matchId", matchId);
		body.put("message", message);
		return propose(sender, body);
	}

	private ResultActions proposeNew(User sender, User to, Consumer<Map<String, Object>> changes) throws Exception {
		return propose(sender, request(to, changes));
	}

	private ResultActions propose(User sender, Map<String, Object> body) throws Exception {
		return mvc.perform(post("/api/v1/proposals").header("Authorization", bearer(sender))
				.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
	}

	private Map<String, Object> request(User to, Consumer<Map<String, Object>> changes) {
		var newMatch = new LinkedHashMap<String, Object>();
		newMatch.put("reservation", reservation());
		newMatch.put("matchTypes", List.of("SINGLES"));
		newMatch.put("maleRecruitCount", 0);
		newMatch.put("femaleRecruitCount", 1);
		newMatch.put("participationFee", 10000);
		newMatch.put("ranked", false);
		changes.accept(newMatch);
		var body = new LinkedHashMap<String, Object>();
		body.put("recipientUserId", to.getId());
		body.put("newMatch", newMatch);
		return body;
	}

	private Map<String, Object> reservation() {
		var reservation = new LinkedHashMap<String, Object>();
		reservation.put("courtId", court.getId());
		reservation.put("courtNumber", "3");
		reservation.put("date", LocalDate.ofInstant(startsAt, TimeConfig.SERVICE_ZONE).toString());
		reservation.put("startTime", "14:00");
		reservation.put("endTime", "16:00");
		return reservation;
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> reservation(Map<String, Object> newMatch) {
		return (Map<String, Object>) newMatch.get("reservation");
	}

	private ResultActions openPublic(User opener) throws Exception {
		var recruitment = Map.of("matchTypes", List.of("SINGLES"), "sameGenderOnly", false, "maleRecruitCount", 0,
				"femaleRecruitCount", 1, "participationFee", 10000);
		return mvc.perform(post("/api/v1/matches").header("Authorization", bearer(opener))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("reservation", reservation(), "recruitment", recruitment))));
	}

	private ResultActions reject(User user, long proposalId) throws Exception {
		return mvc.perform(post("/api/v1/proposals/{proposalId}/reject", proposalId).header("Authorization", bearer(user)));
	}

	private ResultActions cancelRejection(User user, long proposalId) throws Exception {
		return mvc.perform(post("/api/v1/proposals/{proposalId}/cancel-rejection", proposalId)
				.header("Authorization", bearer(user)));
	}

	private Instant respondedAt(long proposalId) {
		entityManager.flush();
		var respondedAt = jdbc.queryForObject("select responded_at from match_proposal where id = ?", Timestamp.class,
				proposalId);
		return respondedAt == null ? null : respondedAt.toInstant();
	}

	private static long proposalId(ResultActions proposed) throws Exception {
		String body = proposed.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.result.proposalId")).longValue();
	}

	private static long newMatchId(ResultActions proposed) throws Exception {
		String body = proposed.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.result.matchId")).longValue();
	}

	private void participate(long matchId, User applicant, MatchApplicationStatus status) {
		var application = MatchApplication.create(entityManager.getReference(Match.class, matchId),
				entityManager.find(User.class, applicant.getId()), now.get());
		entityManager.persist(application);
		entityManager.flush();
		jdbc.update("update match_application set status = ? where id = ?", status.name(), application.getId());
	}

	private void setStatus(long matchId, String status) {
		entityManager.flush();
		jdbc.update("update match_proposal set status = ? where match_id = ?", status, matchId);
	}

	private String matchStatus(long matchId) {
		entityManager.flush();
		return jdbc.queryForObject("select concat_ws(' ', status, cancel_reason) from match where id = ?", String.class,
				matchId);
	}

	private String proposalStatus(long matchId) {
		entityManager.flush();
		return jdbc.queryForObject("select status from match_proposal where match_id = ?", String.class, matchId);
	}

	private Match.MatchBuilder match() {
		return match(host);
	}

	private Match.MatchBuilder match(User opener) {
		var slot = EntityFixtures.courtSlot(court, opener, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		return Match.builder().courtSlot(slot).host(opener).matchTypes(Set.of(MatchType.SINGLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(1)));
	}

	private long open(Match.MatchBuilder builder) {
		var match = builder.build();
		entityManager.persist(match);
		entityManager.flush();
		return match.getId();
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "제안" + UUID.randomUUID().toString().substring(0, 8), gender);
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
