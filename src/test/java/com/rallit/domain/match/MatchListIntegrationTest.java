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
import java.util.Set;
import java.util.UUID;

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
	void runsTheSameNumberOfQueriesRegardlessOfTheNumberOfCourts() throws Exception {
		open(match(court(MAPO), date, "10:00"));
		String auth = bearer(member(Gender.FEMALE));
		long single = countQueries(auth, 1);

		open(match(court(JUNG), date, "11:00"));
		open(match(court(SEODAEMUN), date, "12:00"));

		assertThat(countQueries(auth, 3)).isEqualTo(single);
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
