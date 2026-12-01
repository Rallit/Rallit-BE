package com.rallit.domain.court;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.config.TimeConfig;
import com.rallit.global.storage.PresignedImageStorage;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class EvidenceReviewIntegrationTest extends IntegrationTestSupport {

	private static final String ADMIN_ORIGIN = "https://admin.rallit.co.kr";
	private static final String EVIDENCE_PREFIX = "reservation-evidence/";

	@Autowired private MockMvc mvc;
	@Autowired private ObjectMapper json;
	@Autowired private TokenSessionService sessions;
	@Autowired private UserRepository users;
	@Autowired private CourtRepository courts;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private Clock clock;
	@MockitoBean private PresignedImageStorage presigned;

	private final List<Long> userIds = new ArrayList<>();
	private final List<Long> courtIds = new ArrayList<>();
	private LocalDate date;

	@BeforeEach
	void setUp() {
		date = LocalDate.ofInstant(clock.instant(), TimeConfig.SERVICE_ZONE).plusDays(3);
	}

	@AfterEach
	void tearDown() {
		for (Long courtId : courtIds) {
			jdbc.update("DELETE FROM match WHERE court_slot_id IN (SELECT id FROM court_slot WHERE court_id = ?)", courtId);
			jdbc.update("DELETE FROM court_slot WHERE court_id = ?", courtId);
			jdbc.update("DELETE FROM court WHERE id = ?", courtId);
		}
		for (Long userId : userIds) {
			jdbc.update("DELETE FROM users WHERE id = ?", userId);
		}
	}

	@Test
	void approvingEvidenceAddsTheBadgeWithoutChangingRecruitment() throws Exception {
		Member host = member(Gender.MALE);
		String admin = admin();
		var reservation = openWithEvidence(host, court(), 14);

		admin(get("/api/v1/admin/court-slots").param("size", "50"), admin)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[?(@.courtSlotId == " + reservation.slotId() + ")].matchId")
						.value((int) reservation.matchId()))
				.andExpect(jsonPath("$.result.items[?(@.courtSlotId == " + reservation.slotId() + ")].registrant.userId")
						.value((int) host.id()))
				.andExpect(jsonPath("$.result.items[?(@.courtSlotId == " + reservation.slotId()
						+ ")].evidence.reviewStatus").value("PENDING"));
		var signed = new PresignedImageStorage.SignedRead("https://image-test.s3.example.test/" + EVIDENCE_PREFIX
				+ reservation.evidenceKey() + "?X-Amz-Signature=test", clock.instant().plus(Duration.ofMinutes(10)));
		when(presigned.signRead(EVIDENCE_PREFIX, reservation.evidenceKey())).thenReturn(signed);
		admin(get("/api/v1/admin/court-slots/{id}/evidence/url", reservation.slotId()), admin)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.url").value(signed.url()));

		approveEvidence(admin, reservation.slotId())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.courtSlotId").value(reservation.slotId()))
				.andExpect(jsonPath("$.result.evidence.reviewStatus").value("APPROVED"))
				.andExpect(jsonPath("$.result.evidence.verified").value(true))
				.andExpect(jsonPath("$.result.evidence.reviewedAt").isString());
		assertThat(matchStatus(reservation.matchId())).isEqualTo("RECRUITING");
		Member viewer = member(Gender.FEMALE);
		mvc.perform(get("/api/v1/matches/{matchId}", reservation.matchId()).header("Authorization", viewer.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.matchStatus").value("RECRUITING"))
				.andExpect(jsonPath("$.result.evidenceVerified").value(true));
		hostApplications(host, reservation.matchId())
				.andExpect(jsonPath("$.result.match.status").value("RECRUITING"))
				.andExpect(jsonPath("$.result.match.evidence.verified").value(true))
				.andExpect(jsonPath("$.result.match.evidence.reviewedAt").isString());

		approveEvidence(admin, reservation.slotId())
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EVIDENCE_REVIEW_NOT_PENDING"));
		rejectEvidence(admin, reservation.slotId(), "사유").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EVIDENCE_REVIEW_NOT_PENDING"));
	}

	@Test
	void rejectingEvidenceCancelsTheMatchAndReleasesTheReservedTime() throws Exception {
		Member host = member(Gender.MALE);
		String admin = admin();
		long courtId = court();
		var reservation = openWithEvidence(host, courtId, 14);

		rejectEvidence(admin, reservation.slotId(), " ").andExpect(status().isBadRequest());
		rejectEvidence(admin, reservation.slotId(), " 예약자명이 보이지 않습니다. ")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.evidence.reviewStatus").value("REJECTED"))
				.andExpect(jsonPath("$.result.evidence.verified").value(false))
				.andExpect(jsonPath("$.result.evidence.rejectionReason").value("예약자명이 보이지 않습니다."));

		assertThat(jdbc.queryForMap("""
				SELECT status, cancel_reason, canceled_at IS NOT NULL AS canceled FROM match WHERE id = ?
				""", reservation.matchId())).containsEntry("status", "CANCELED")
				.containsEntry("cancel_reason", "예약자명이 보이지 않습니다.").containsEntry("canceled", true);
		Member applicant = member(Gender.FEMALE);
		mvc.perform(get("/api/v1/matches").header("Authorization", applicant.bearer()).param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[?(@.matchId == " + reservation.matchId() + ")]").isEmpty());
		mvc.perform(post("/api/v1/matches/{matchId}/applications", reservation.matchId())
						.header("Authorization", applicant.bearer()).contentType(MediaType.APPLICATION_JSON)
						.content("{\"refundPolicyAgreed\":true}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));
		hostApplications(host, reservation.matchId())
				.andExpect(jsonPath("$.result.match.status").value("CANCELED"))
				.andExpect(jsonPath("$.result.match.evidence.reviewStatus").value("REJECTED"))
				.andExpect(jsonPath("$.result.match.evidence.rejectionReason").value("예약자명이 보이지 않습니다."));
		open(host, courtId, 14).andExpect(status().isCreated());

		var confirmed = openWithEvidence(host, courtId, 18);
		jdbc.update("UPDATE match SET status = 'CONFIRMED' WHERE id = ?", confirmed.matchId());
		rejectEvidence(admin, confirmed.slotId(), "사유").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));
		assertThat(jdbc.queryForMap("""
				SELECT s.evidence_review_status, m.status FROM court_slot s JOIN match m ON m.court_slot_id = s.id
				WHERE s.id = ?
				""", confirmed.slotId())).containsEntry("evidence_review_status", "PENDING")
				.containsEntry("status", "CONFIRMED");
	}

	@Test
	void appliesOnlyOneOfConcurrentApprovalAndRejectionOfTheSameEvidence() throws Exception {
		Member host = member(Gender.MALE);
		String admin = admin();
		long courtId = court();
		var reservations = new ArrayList<Reservation>();
		for (int hour = 6; hour < 16; hour += 2) {
			reservations.add(openWithEvidence(host, courtId, hour));
		}
		var executor = Executors.newFixedThreadPool(2);
		try {
			for (var reservation : reservations) {
				var barrier = new CyclicBarrier(2);
				var approval = executor.submit(() -> {
					barrier.await();
					return approveEvidence(admin, reservation.slotId()).andReturn().getResponse().getStatus();
				});
				var rejection = executor.submit(() -> {
					barrier.await();
					return rejectEvidence(admin, reservation.slotId(), "예약자명이 보이지 않습니다.")
							.andReturn().getResponse().getStatus();
				});
				int approved = approval.get(30, TimeUnit.SECONDS);
				int rejected = rejection.get(30, TimeUnit.SECONDS);

				assertThat(List.of(approved, rejected)).as("court slot %d", reservation.slotId())
						.containsExactlyInAnyOrder(200, 409);
				var expected = approved == 200
						? Map.of("evidence_review_status", "APPROVED", "status", "RECRUITING")
						: Map.of("evidence_review_status", "REJECTED", "status", "CANCELED");
				assertThat(jdbc.queryForMap("""
						SELECT s.evidence_review_status, m.status FROM court_slot s JOIN match m ON m.court_slot_id = s.id
						WHERE s.id = ?
						""", reservation.slotId())).as("court slot %d", reservation.slotId())
						.containsAllEntriesOf(expected);
			}
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	void restrictsEvidenceReviewToAdminsAndSubmittedEvidence() throws Exception {
		Member host = member(Gender.MALE);
		long slotId = slotId(matchId(open(host, court(), 14)));
		String admin = admin();

		mvc.perform(post("/api/v1/admin/court-slots/{id}/evidence/approve", slotId)).andExpect(status().isForbidden());
		approveEvidence(host.bearer(), slotId).andExpect(status().isUnauthorized());
		admin(get("/api/v1/admin/court-slots"), host.bearer()).andExpect(status().isUnauthorized());
		Member demoted = member(Gender.FEMALE);
		jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", demoted.id());
		String demotedAdmin = bearer(demoted.id(), LoginTarget.ADMIN);
		jdbc.update("UPDATE users SET role = 'USER' WHERE id = ?", demoted.id());
		admin(get("/api/v1/admin/court-slots"), demotedAdmin).andExpect(status().isForbidden());
		approveEvidence(demotedAdmin, slotId).andExpect(status().isForbidden());

		admin(get("/api/v1/admin/court-slots/{id}/evidence/url", slotId), admin)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("EVIDENCE_NOT_SUBMITTED"));
		approveEvidence(admin, slotId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EVIDENCE_REVIEW_NOT_PENDING"));
		approveEvidence(admin, Long.MAX_VALUE)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("COURT_SLOT_NOT_FOUND"));
		assertThat(jdbc.queryForObject("SELECT evidence_review_status FROM court_slot WHERE id = ?", String.class,
				slotId)).isEqualTo("NOT_SUBMITTED");
	}

	private Reservation openWithEvidence(Member host, long courtId, int startHour) throws Exception {
		long matchId = matchId(open(host, courtId, startHour));
		long slotId = slotId(matchId);
		String evidenceKey = UUID.randomUUID() + ".jpg";
		jdbc.update("UPDATE court_slot SET evidence_file_key = ?, evidence_review_status = 'PENDING' WHERE id = ?",
				evidenceKey, slotId);
		return new Reservation(matchId, slotId, evidenceKey);
	}

	private ResultActions open(Member host, long courtId, int startHour) throws Exception {
		var reservation = new LinkedHashMap<String, Object>();
		reservation.put("courtId", courtId);
		reservation.put("courtNumber", "3");
		reservation.put("date", date.toString());
		reservation.put("startTime", "%02d:00".formatted(startHour));
		reservation.put("endTime", "%02d:00".formatted(startHour + 2));
		var recruitment = Map.of("matchTypes", List.of("MIXED_DOUBLES"), "sameGenderOnly", false,
				"maleRecruitCount", 1, "femaleRecruitCount", 2, "participationFee", 10000);
		return mvc.perform(post("/api/v1/matches").header("Authorization", host.bearer())
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("reservation", reservation, "recruitment", recruitment))));
	}

	private long matchId(ResultActions created) throws Exception {
		var response = created.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return json.readTree(response).path("result").path("matchId").asLong();
	}

	private ResultActions hostApplications(Member host, long matchId) throws Exception {
		return mvc.perform(get("/api/v1/host/matches/{matchId}/applications", matchId)
				.header("Authorization", host.bearer()));
	}

	private ResultActions approveEvidence(String admin, long slotId) throws Exception {
		return admin(post("/api/v1/admin/court-slots/{id}/evidence/approve", slotId), admin);
	}

	private ResultActions rejectEvidence(String admin, long slotId, String reason) throws Exception {
		return admin(post("/api/v1/admin/court-slots/{id}/evidence/reject", slotId)
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("reason", reason))), admin);
	}

	private ResultActions admin(MockHttpServletRequestBuilder request, String bearer) throws Exception {
		return mvc.perform(request.header("Origin", ADMIN_ORIGIN).header("Authorization", bearer));
	}

	private long slotId(long matchId) {
		return jdbc.queryForObject("SELECT court_slot_id FROM match WHERE id = ?", Long.class, matchId);
	}

	private String matchStatus(long matchId) {
		return jdbc.queryForObject("SELECT status FROM match WHERE id = ?", String.class, matchId);
	}

	private long court() {
		Court court = courts.save(EntityFixtures.court());
		courtIds.add(court.getId());
		return court.getId();
	}

	private Member member(Gender gender) {
		var user = users.save(EntityFixtures.user(entityManager, "검수" + UUID.randomUUID().toString().substring(0, 8),
				gender));
		userIds.add(user.getId());
		return new Member(user.getId(), bearer(user.getId(), LoginTarget.SERVICE));
	}

	private String admin() {
		var user = users.save(EntityFixtures.user(entityManager, "운영" + UUID.randomUUID().toString().substring(0, 8),
				Gender.FEMALE));
		userIds.add(user.getId());
		jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", user.getId());
		return bearer(user.getId(), LoginTarget.ADMIN);
	}

	private String bearer(long userId, LoginTarget target) {
		return "Bearer " + sessions.login(userId, target).accessToken();
	}

	private record Member(long id, String bearer) {
	}

	private record Reservation(long matchId, long slotId, String evidenceKey) {
	}
}
