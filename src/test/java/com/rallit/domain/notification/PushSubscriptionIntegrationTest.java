package com.rallit.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class PushSubscriptionIntegrationTest extends IntegrationTestSupport {

	private static final String PATH = "/api/v1/users/me/push-subscriptions";
	private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/device-1:APA91b_x";
	private static final String P256DH =
			"BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
	private static final String AUTH = "BTBZMqHH6r4Tts7J_aSIgg";
	private static final FakePushService.VapidKeyPair KEYS = FakePushService.vapidKeys();

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private TokenSessionService sessions;

	private User me;
	private User other;

	@DynamicPropertySource
	static void keys(DynamicPropertyRegistry registry) {
		registry.add("rallit.web-push.public-key", KEYS::publicKey);
		registry.add("rallit.web-push.private-key", KEYS::privateKey);
	}

	@BeforeEach
	void setUp() {
		me = member();
		other = member();
	}

	@Test
	void givesTheKeyTheBrowserSubscribesWith() throws Exception {
		mvc.perform(get("/api/v1/web-push/public-key").header("Authorization", bearer(me)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.publicKey").value(KEYS.publicKey()));
	}

	@Test
	void storesWhatTheBrowserSendsAsIs() throws Exception {
		String fromBrowser = """
				{"endpoint": "%s", "expirationTime": null, "keys": {"p256dh": "%s", "auth": "%s"}}
				""".formatted(ENDPOINT, P256DH, AUTH);

		mvc.perform(put(PATH).header("Authorization", bearer(me)).contentType(MediaType.APPLICATION_JSON)
						.content(fromBrowser))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.subscriptionId").isNumber());

		assertThat(jdbc.queryForMap("select user_id, endpoint, p256dh, auth from push_subscription"))
				.containsEntry("user_id", me.getId()).containsEntry("endpoint", ENDPOINT)
				.containsEntry("p256dh", P256DH).containsEntry("auth", AUTH);
	}

	@Test
	void keepsOneSubscriptionWhenTheSameBrowserRegistersAgain() throws Exception {
		long first = register(me, ENDPOINT);
		String changedAuth = "AAAAAAAAAAAAAAAAAAAAAA";

		register(me, ENDPOINT, P256DH, changedAuth).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.subscriptionId").value(first));

		assertThat(jdbc.queryForList("select auth from push_subscription", String.class)).containsExactly(changedAuth);
	}

	@Test
	void movesTheBrowserToTheMemberWhoLoggedInLast() throws Exception {
		register(me, ENDPOINT);

		register(other, ENDPOINT);

		assertThat(owners()).containsExactly(other.getId());
	}

	@Test
	void keepsTheTenMostRecentBrowsers() throws Exception {
		register(other, "https://web.push.apple.com/other");
		for (int device = 1; device <= 11; device++) {
			register(me, "https://web.push.apple.com/device" + device);
		}

		assertThat(jdbc.queryForList("select endpoint from push_subscription where user_id = ? order by id",
				String.class, me.getId())).hasSize(10).doesNotContain("https://web.push.apple.com/device1")
				.contains("https://web.push.apple.com/device2", "https://web.push.apple.com/device11");
		assertThat(owners()).contains(other.getId());
	}

	@Test
	void stopsSendingToABrowserThatUnsubscribed() throws Exception {
		long id = register(me, ENDPOINT);

		remove(me, id).andExpect(status().isNoContent());
		remove(me, id).andExpect(status().isNoContent());

		assertThat(owners()).isEmpty();
	}

	@Test
	void doesNotRemoveAnotherMembersBrowser() throws Exception {
		long id = register(me, ENDPOINT);

		remove(other, id).andExpect(status().isNoContent());

		assertThat(owners()).containsExactly(me.getId());
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"https://fcm.googleapis.com/wp/abc%3Ddef",
			"https://updates.push.services.mozilla.com/wpush/v2/gAAAA_-",
			"https://web.push.apple.com/QGuQyavXutnMH",
			"https://wns2-par02p.notify.windows.com/w/?token=BQYAAA%2bB"})
	void acceptsEveryBrowsersPushService(String endpoint) throws Exception {
		register(me, endpoint, P256DH, AUTH).andExpect(status().isOk());
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"http://fcm.googleapis.com/fcm/send/a",
			"https://127.0.0.1/fcm/send/a",
			"https://169.254.169.254/latest/meta-data",
			"https://evil.example/fcm.googleapis.com/a",
			"https://fcm.googleapis.com.evil.example/a",
			"https://fcm.googleapis.com@evil.example/a",
			"https://fcm.googleapis.com:8443/a",
			"https://evil.example#.push.apple.com/a",
			"https://evil.example/.push.apple.com/a",
			"https://a.b.push.apple.com/a",
			"https://web.push.apple.com/a b",
			"https://web.push.apple.com/%zz",
			"https://web.push.apple.com"})
	void refusesAddressesThatAreNotAPushService(String endpoint) throws Exception {
		register(me, endpoint, P256DH, AUTH).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));

		assertThat(owners()).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({"short, " + AUTH, P256DH + ", short", "'', ''"})
	void refusesBrokenKeys(String p256dh, String auth) throws Exception {
		register(me, ENDPOINT, p256dh, auth).andExpect(status().isBadRequest());
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"endpoint\": \"" + ENDPOINT + "\"}", "{\"endpoint\": \"" + ENDPOINT + "\", \"keys\": {}}"})
	void refusesMissingValues(String body) throws Exception {
		mvc.perform(put(PATH).header("Authorization", bearer(me)).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isBadRequest());
	}

	@Test
	void requiresLogin() throws Exception {
		mvc.perform(get("/api/v1/web-push/public-key")).andExpect(status().isUnauthorized());
		mvc.perform(put(PATH).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
		mvc.perform(delete(PATH + "/1")).andExpect(status().isUnauthorized());
	}

	private long register(User user, String endpoint) throws Exception {
		return JsonPath.<Number>read(register(user, endpoint, P256DH, AUTH).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString(), "$.result.subscriptionId").longValue();
	}

	private ResultActions register(User user, String endpoint, String p256dh, String auth) throws Exception {
		return mvc.perform(put(PATH).header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"endpoint": "%s", "keys": {"p256dh": "%s", "auth": "%s"}}
						""".formatted(endpoint, p256dh, auth)));
	}

	private ResultActions remove(User user, long id) throws Exception {
		return mvc.perform(delete(PATH + "/" + id).header("Authorization", bearer(user)));
	}

	private List<Long> owners() {
		return jdbc.queryForList("select user_id from push_subscription", Long.class);
	}

	private String bearer(User user) {
		return "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken();
	}

	private User member() {
		var user = EntityFixtures.user(entityManager, "푸시" + UUID.randomUUID().toString().substring(0, 8), Gender.MALE);
		entityManager.persist(user);
		entityManager.flush();
		return user;
	}
}
