package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class MatchListIntegrationTest extends IntegrationTestSupport {

	private static final String MAPO = "11440";
	private static final String JUNG = "11140";
	private static final String SEODAEMUN = "11410";
	private static final String YONGSAN = "11170";
	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	@Autowired private MockMvc mvc;
	@Autowired private EntityManager entityManager;
	@Autowired private AreaRepository areas;
	@Autowired private TokenSessionService sessions;
	@Autowired private Clock clock;

	private LocalDate date;
	private User host;

	@BeforeEach
	void setUp() {
		date = LocalDate.ofInstant(clock.instant(), SEOUL).plusDays(3);
		host = member(Gender.MALE);
	}

	@Test
	void ranksByActivityAreaThenNtrpThenStartTimeWithoutHidingAnyMatch() throws Exception {
		var mapo = court(MAPO);
		var jung = court(JUNG);
		long neither = open(ntrp(match(jung, date, "08:00"), "3.5", "4.0"));
		long withoutArea = open(match(court(null), date, "09:00"));
		long ntrpOnly = open(ntrp(match(jung, date, "10:00"), "3.0", null));
		long areaOnly = open(ntrp(match(mapo, date, "11:00"), "1.0", "2.5"));
		long areaWithoutBounds = open(match(mapo, date, "12:00"));
		long bothLater = open(ntrp(match(mapo, date, "14:00"), "2.5", "3.0"));
		long bothEarlier = open(ntrp(match(mapo, date, "13:00"), null, "3.0"));
		long bothSameTime = open(ntrp(match(mapo, date, "14:00"), "3.0", "3.0"));
		String auth = bearer(member(Gender.FEMALE));
		Long[] recommended = {bothEarlier, bothLater, bothSameTime, areaOnly, areaWithoutBounds, ntrpOnly, neither,
				withoutArea};

		assertIds(list(auth), recommended);
		assertIds(list(auth, "sort", "RECOMMENDED"), recommended);
		assertIds(list(auth, "sort", "EARLIEST"), neither, withoutArea, ntrpOnly, areaOnly, areaWithoutBounds,
				bothEarlier, bothLater, bothSameTime);
		assertBadRequest(list(auth, "sort", "DISTANCE"), "COMMON400");
	}

	@Test
	void ranksByNtrpAndStartTimeForMembersWithoutActivityAreas() throws Exception {
		long unfit = open(ntrp(match(court(MAPO), date, "10:00"), "3.5", "4.0"));
		long later = open(ntrp(match(court(MAPO), date, "13:00"), "2.5", "3.5"));
		long earlier = open(ntrp(match(court(JUNG), date, "12:00"), "2.5", "3.5"));
		var viewer = member(Gender.FEMALE);
		viewer.getActivityAreas().clear();

		assertIds(list(bearer(viewer)), earlier, later, unfit);
	}

	@Test
	void keepsTheRecommendedOrderAcrossPagesAndWithFilters() throws Exception {
		var jung = court(JUNG);
		long areaMatched = open(ntrp(match(court(MAPO), date.plusDays(1), "10:00"), "3.5", "4.0"));
		long ntrpMatched = open(ntrp(match(jung, date, "11:00"), "2.5", "3.5"));
		long unmatched = open(ntrp(match(jung, date, "10:00"), "3.5", "4.0"));
		String auth = bearer(member(Gender.FEMALE));
		long[] expected = {areaMatched, ntrpMatched, unmatched};

		for (int page = 0; page < expected.length; page++) {
			list(auth, "size", "1", "page", String.valueOf(page))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.items[0].matchId").value(expected[page]))
					.andExpect(jsonPath("$.result.totalElements").value(3))
					.andExpect(jsonPath("$.result.hasNext").value(page < 2));
		}
		assertBadRequest(list(auth, "size", "1", "page", "3"), "MATCH_PAGE_OUT_OF_RANGE");
		assertIds(list(auth, "areaCodes", JUNG), ntrpMatched, unmatched);
		assertIds(list(auth, "areaCodes", JUNG, "sort", "EARLIEST"), unmatched, ntrpMatched);
	}

	@Test
	void showsCourtAreaOrNullWhenTheCourtHasNoArea() throws Exception {
		open(match(court(JUNG), date, "10:00"));
		open(match(court(null), date, "11:00"));

		list(bearer(member(Gender.FEMALE)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.items[0].areaCode").value(JUNG))
				.andExpect(jsonPath("$.result.items[0].areaName").value("중구"))
				.andExpect(jsonPath("$.result.items[1].areaCode").value(nullValue()))
				.andExpect(jsonPath("$.result.items[1].areaName").value(nullValue()));
	}

	@Test
	void showsTheHostGenderInListAndDetailOnlyWhenOnlyThatGenderIsRecruited() throws Exception {
		var court = court(MAPO);
		long byMan = open(match(court, date, "10:00").sameGenderOnly(true));
		host = member(Gender.FEMALE);
		long byWoman = open(match(court, date, "11:00"));
		String auth = bearer(member(Gender.FEMALE));

		list(auth, "sort", "EARLIEST")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.items[0].sameGenderOnly").value(true))
				.andExpect(jsonPath("$.result.items[0].hostGender").value("MALE"))
				.andExpect(jsonPath("$.result.items[1].sameGenderOnly").value(false))
				.andExpect(jsonPath("$.result.items[1].hostGender").value(nullValue()));
		detail(auth, byMan)
				.andExpect(jsonPath("$.result.sameGenderOnly").value(true))
				.andExpect(jsonPath("$.result.hostGender").value("MALE"));
		detail(auth, byWoman)
				.andExpect(jsonPath("$.result.sameGenderOnly").value(false))
				.andExpect(jsonPath("$.result.hostGender").value(nullValue()));
	}

	@Test
	void showsWhetherTheMatchIsRankedInListAndDetail() throws Exception {
		var court = court(MAPO);
		long ranked = open(match(court, date, "10:00").ranked(true));
		long unranked = open(match(court, date, "11:00"));
		String auth = bearer(member(Gender.FEMALE));

		list(auth, "sort", "EARLIEST")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].matchId").value(ranked))
				.andExpect(jsonPath("$.result.items[0].ranked").value(true))
				.andExpect(jsonPath("$.result.items[1].matchId").value(unranked))
				.andExpect(jsonPath("$.result.items[1].ranked").value(false));
		detail(auth, ranked).andExpect(jsonPath("$.result.ranked").value(true));
		detail(auth, unranked).andExpect(jsonPath("$.result.ranked").value(false));
	}

	@Test
	void runsTheSameNumberOfQueriesRegardlessOfTheNumberOfCourtsAndHosts() throws Exception {
		open(match(court(MAPO), date, "10:00").sameGenderOnly(true));
		String auth = bearer(member(Gender.FEMALE));
		long single = countQueries(auth, 1);

		host = member(Gender.FEMALE);
		open(match(court(JUNG), date, "11:00").sameGenderOnly(true));
		host = member(Gender.MALE);
		open(match(court(SEODAEMUN), date, "12:00").sameGenderOnly(true));

		assertThat(countQueries(auth, 3)).isEqualTo(single);
	}

	@Test
	void appliesTheSameTimeWindowToEverySelectedDate() throws Exception {
		var court = court(MAPO);
		var nextDate = date.plusDays(2);
		long first = open(match(court, date, "14:00"));
		long second = open(match(court, nextDate, "15:00"));
		open(match(court, date, "13:00"));
		open(match(court, nextDate, "16:00"));
		open(match(court, date.plusDays(1), "14:00"));
		String auth = bearer(member(Gender.FEMALE));

		assertIds(list(auth, "dates", date.toString(), "dates", nextDate.toString(),
				"startTimeFrom", "14:00", "startTimeTo", "17:00"), first, second);
		assertIds(list(auth, "dates", date + "," + nextDate, "startTimeFrom", "14:00", "startTimeTo", "17:00"),
				first, second);
		list(auth, "dates", date.toString(), "dates", nextDate.toString())
				.andExpect(jsonPath("$.result.totalElements").value(4));
	}

	@Test
	void includesEveryStartTimeFromTheFirstToTheLastSelectedDate() throws Exception {
		var court = court(MAPO);
		var lastDate = date.plusDays(2);
		open(match(court, date.minusDays(1), "23:00"));
		long firstMidnight = open(match(court, date, "00:00"));
		open(match(court, date.plusDays(1), "12:00"));
		long lastNight = open(match(court, lastDate, "23:00"));
		open(match(court, lastDate.plusDays(1), "00:00"));
		String auth = bearer(member(Gender.FEMALE));

		assertIds(list(auth, "dates", lastDate + "," + date), firstMidnight, lastNight);
		assertIds(list(auth, "dates", date.toString()), firstMidnight);
		assertIds(list(auth, "dates", "0001-01-01,9999-12-31"));
	}

	@Test
	void appliesTheTimeWindowToEveryDateWhenNoDateIsSelected() throws Exception {
		var court = court(MAPO);
		long afternoon = open(match(court, date, "14:00"));
		long nextDayAfternoon = open(match(court, date.plusDays(1), "15:00"));
		long evening = open(match(court, date.plusDays(20), "22:00"));
		long pastMidnight = open(match(court, date.plusDays(21), "23:00"));
		open(match(court, date, "10:00"));
		String auth = bearer(member(Gender.FEMALE));

		assertIds(list(auth, "startTimeFrom", "14:00", "startTimeTo", "17:00"), afternoon, nextDayAfternoon);
		assertIds(list(auth, "startTimeFrom", "14:00"), afternoon, nextDayAfternoon, evening, pastMidnight);
		assertIds(list(auth, "startTimeFrom", "15:00", "startTimeTo", "24:00"), nextDayAfternoon, evening);
	}

	@Test
	void acceptsMidnightAsTheEndTime() throws Exception {
		var court = court(MAPO);
		long untilMidnight = open(match(court, date, "22:00"));
		long pastMidnight = open(match(court, date, "23:00"));
		open(match(court, date.plusDays(1), "00:00"));
		String auth = bearer(member(Gender.FEMALE));

		assertIds(list(auth, "dates", date.toString(), "startTimeFrom", "22:00", "startTimeTo", "24:00"), untilMidnight);
		assertIds(list(auth, "dates", date.toString(), "startTimeFrom", "22:00"), untilMidnight, pastMidnight);
	}

	@Test
	void rejectsInvalidDatesAndTimes() throws Exception {
		String auth = bearer(member(Gender.FEMALE));
		String fifteenDates = IntStream.range(0, 15).mapToObj(day -> date.plusDays(day).toString())
				.collect(Collectors.joining(","));

		assertBadRequest(list(auth, "dates", fifteenDates), "COMMON400");
		assertBadRequest(list(auth, "dates", date + ","), "COMMON400");
		assertBadRequest(list(auth, "dates", date + ",2026-02-30"), "COMMON400");
		assertBadRequest(list(auth, "dates", date.toString(), "startTimeFrom", "24:00"), "COMMON400");
		assertBadRequest(list(auth, "startTimeFrom", "14:00:01"), "COMMON400");
		assertBadRequest(list(auth, "dates", date.toString(), "startTimeTo", "24:01"), "COMMON400");
		assertBadRequest(list(auth, "dates", date.toString(), "startTimeTo", "9:00"), "COMMON400");
		assertBadRequest(list(auth, "startTimeFrom", "14:00", "startTimeTo", "13:00"), "MATCH_INVALID_TIME_RANGE");
		assertBadRequest(list(auth, "startTimeTo", "00:00"), "MATCH_INVALID_TIME_RANGE");
		assertBadRequest(list(auth, "dates", date.toString(), "startTimeFrom", "14:00", "startTimeTo", "14:00"),
				"MATCH_INVALID_TIME_RANGE");
	}

	@ParameterizedTest
	@ValueSource(strings = {"sort", "dates", "startTimeFrom", "startTimeTo", "matchTypes", "areaCodes", "minNtrp",
			"maxNtrp", "sameGenderOnly", "applicableOnly", "rankedOnly"})
	void treatsAnEmptyValueAsNoCondition(String parameter) throws Exception {
		long first = open(match(court(MAPO), date, "10:00"));
		long second = open(match(court(JUNG), date, "22:00").sameGenderOnly(true));

		assertIds(list(bearer(member(Gender.FEMALE)), parameter, ""), first, second);
	}

	@Test
	void filtersByUpToThreeCourtAreas() throws Exception {
		long mapo = open(match(court(MAPO), date, "10:00"));
		long jung = open(match(court(JUNG), date, "11:00"));
		open(match(court(SEODAEMUN), date, "12:00"));
		open(match(court(null), date, "13:00"));
		String auth = bearer(member(Gender.FEMALE));

		assertIds(list(auth, "areaCodes", JUNG), jung);
		assertIds(list(auth, "areaCodes", MAPO, "areaCodes", JUNG), mapo, jung);
		list(auth, "areaCodes", String.join(",", MAPO, JUNG, SEODAEMUN))
				.andExpect(jsonPath("$.result.totalElements").value(3));
		assertBadRequest(list(auth, "areaCodes", String.join(",", MAPO, JUNG, SEODAEMUN, YONGSAN)), "COMMON400");
		assertBadRequest(list(auth, "areaCodes", MAPO + ","), "COMMON400");
		assertBadRequest(list(auth, "areaCodes", MAPO + ",99999"), "MATCH_INVALID_SEARCH_AREA");
	}

	@Test
	void filtersByOverlappingNtrpRangeIncludingBoundariesAndOpenBounds() throws Exception {
		var court = court(MAPO);
		long low = open(ntrp(match(court, date, "10:00"), "1.0", "2.0"));
		long middle = open(ntrp(match(court, date, "11:00"), "2.5", "3.0"));
		long high = open(ntrp(match(court, date, "12:00"), "3.5", "4.0"));
		long upTo = open(ntrp(match(court, date, "13:00"), null, "2.0"));
		long from = open(ntrp(match(court, date, "14:00"), "3.5", null));
		long open = open(ntrp(match(court, date, "15:00"), null, null));
		String auth = bearer(member(Gender.FEMALE));

		assertIds(list(auth, "sort", "EARLIEST", "minNtrp", "2.0", "maxNtrp", "2.5"), low, middle, upTo, open);
		assertIds(list(auth, "sort", "EARLIEST", "minNtrp", "3.0", "maxNtrp", "3.0"), middle, open);
		assertIds(list(auth, "sort", "EARLIEST", "minNtrp", "3.0"), middle, high, from, open);
		assertIds(list(auth, "sort", "EARLIEST", "maxNtrp", "2.0"), low, upTo, open);
		assertIds(list(auth, "sort", "EARLIEST", "minNtrp", "4.0", "maxNtrp", "4.0"), high, from, open);
	}

	@ParameterizedTest
	@CsvSource({"3.0, 2.5", "0.5, 3.0", "2.0, 4.5", "2.2, 3.0", ", 4.5", "0.5,"})
	void rejectsUnsupportedOrReversedNtrpRanges(String min, String max) throws Exception {
		assertBadRequest(list(bearer(member(Gender.FEMALE)), "minNtrp", min == null ? "" : min,
				"maxNtrp", max == null ? "" : max), "MATCH_INVALID_SEARCH_NTRP");
	}

	@Test
	void sameGenderOnlyShowsMatchesOpenedBySameGenderHostsForTheirGender() throws Exception {
		var court = court(MAPO);
		long byMan = open(match(court, date, "10:00").sameGenderOnly(true));
		open(match(court, date, "11:00"));
		host = member(Gender.FEMALE);
		long byWoman = open(match(court, date, "12:00").sameGenderOnly(true));

		String woman = bearer(member(Gender.FEMALE));
		assertIds(list(woman, "sameGenderOnly", "true"), byWoman);
		assertIds(list(woman, "sameGenderOnly", "true", "applicableOnly", "true"), byWoman);
		assertIds(list(bearer(member(Gender.MALE)), "sameGenderOnly", "true"), byMan);
		list(woman).andExpect(jsonPath("$.result.totalElements").value(3));
	}

	@Test
	void rankedOnlyShowsOnlyRankedMatches() throws Exception {
		var mapo = court(MAPO);
		long first = open(match(mapo, date, "10:00").ranked(true));
		long unranked = open(match(mapo, date, "11:00"));
		long second = open(match(court(JUNG), date, "12:00").ranked(true));
		var viewer = member(Gender.FEMALE);
		String auth = bearer(viewer);

		assertIds(list(auth, "sort", "EARLIEST", "rankedOnly", "true"), first, second);
		assertIds(list(auth, "sort", "EARLIEST", "rankedOnly", "false"), first, unranked, second);
		assertIds(list(auth, "sort", "EARLIEST"), first, unranked, second);
		assertIds(list(auth, "rankedOnly", "true", "areaCodes", JUNG), second);
		list(auth, "rankedOnly", "true", "size", "1")
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.hasNext").value(true));
		entityManager.persist(EntityFixtures.matchApplication(entityManager.find(Match.class, first), viewer));
		assertIds(list(auth, "rankedOnly", "true", "applicableOnly", "true"), second);
		assertBadRequest(list(auth, "rankedOnly", "ranked"), "COMMON400");
	}

	@Test
	void combinesEveryFilterAndCountsOnlyMatchingItems() throws Exception {
		var mapo = court(MAPO);
		var viewer = member(Gender.MALE);
		long expected = open(ntrp(match(mapo, date, "14:00").sameGenderOnly(true), "2.0", "3.0"));
		long applied = open(ntrp(match(mapo, date, "15:00").sameGenderOnly(true), "2.0", "3.0"));
		open(ntrp(match(court(JUNG), date, "14:00").sameGenderOnly(true), "2.0", "3.0"));
		open(ntrp(match(mapo, date, "14:00").sameGenderOnly(true), "3.5", "4.0"));
		open(ntrp(match(mapo, date, "14:00"), "2.0", "3.0"));
		open(ntrp(match(mapo, date, "13:00").sameGenderOnly(true), "2.0", "3.0"));
		open(ntrp(match(mapo, date.plusDays(1), "14:00").sameGenderOnly(true), "2.0", "3.0"));
		open(ntrp(match(mapo, date, "14:00").sameGenderOnly(true).matchTypes(Set.of(MatchType.RALLY)), "2.0", "3.0"));
		entityManager.persist(EntityFixtures.matchApplication(entityManager.find(Match.class, applied), viewer));
		String auth = bearer(viewer);
		String[] filters = {"dates", date.toString(), "startTimeFrom", "14:00", "startTimeTo", "24:00",
				"matchTypes", "SINGLES", "areaCodes", MAPO, "minNtrp", "2.5", "maxNtrp", "2.5", "sameGenderOnly", "true"};

		assertIds(list(auth, filters), expected, applied);
		assertIds(list(auth, with(filters, "applicableOnly", "true")), expected);
		list(auth, with(filters, "size", "1"))
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.hasNext").value(true));
		assertBadRequest(list(auth, with(filters, "size", "1", "page", "2")), "MATCH_PAGE_OUT_OF_RANGE");
	}

	private static String[] with(String[] params, String... more) {
		return Stream.concat(Arrays.stream(params), Arrays.stream(more)).toArray(String[]::new);
	}

	private static Match.MatchBuilder ntrp(Match.MatchBuilder match, String min, String max) {
		return match.minNtrp(min == null ? null : new BigDecimal(min)).maxNtrp(max == null ? null : new BigDecimal(max));
	}

	private static void assertIds(ResultActions result, Long... matchIds) throws Exception {
		String body = result.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(matchIds.length))
				.andReturn().getResponse().getContentAsString();
		assertThat(JsonPath.<List<Number>>read(body, "$.result.items[*].matchId"))
				.extracting(Number::longValue).containsExactly(matchIds);
	}

	private static void assertBadRequest(ResultActions result, String code) throws Exception {
		result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(code));
	}

	private long countQueries(String auth, int expectedItems) throws Exception {
		entityManager.clear();
		var statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();
			list(auth).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.items.length()").value(expectedItems));
			return statistics.getPrepareStatementCount();
		} finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	private ResultActions detail(String auth, long matchId) throws Exception {
		return mvc.perform(get("/api/v1/matches/{matchId}", matchId).header("Authorization", auth))
				.andExpect(status().isOk());
	}

	private ResultActions list(String auth, String... params) throws Exception {
		var request = get("/api/v1/matches").header("Authorization", auth);
		for (int i = 0; i < params.length; i += 2) {
			request.param(params[i], params[i + 1]);
		}
		return mvc.perform(request);
	}

	private Match.MatchBuilder match(Court court, LocalDate date, String start) {
		var startsAt = date.atTime(LocalTime.parse(start)).atZone(SEOUL).toInstant();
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

	private Court court(String areaCode) {
		var court = Court.builder().area(areaCode == null ? null : areas.findByCode(areaCode).orElseThrow())
				.name("목록 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		return court;
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "목록" + UUID.randomUUID().toString().substring(0, 8), gender);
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
