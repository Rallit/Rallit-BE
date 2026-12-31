package com.rallit.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.rallit.support.DeploymentTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NginxConfigurationTest extends DeploymentTestSupport {

	private static final String NGINX_IMAGE =
			"nginx@sha256:25a0ee122bb000ec1286aa01f6dd34c8e01fb1a2c730e723398c513093cdc2c8";

	private static final String REQUESTS_WHILE_THE_APP_IS_DOWN = """
			rm -f /var/log/nginx/access.log /var/log/nginx/error.log
			nginx || exit 1
			location='latitude=37.558651&longitude=127.004377'
			call() { curl -s -o /dev/null -H 'Host: api.rallit.co.kr' "$@"; }
			call -H "Referer: https://rallit.co.kr/courts?$location" "http://127.0.0.1/api/v1/courts/search?$location"
			call "http://127.0.0.1/api/v1/courts/search/?$location"
			call http://127.0.0.1/api/v1/matches
			cat /var/log/nginx/access.log /var/log/nginx/error.log
			""";

	private static final String REQUEST_ECHOED_BY_THE_APP = """
			cat > /etc/nginx/conf.d/app.conf <<'CONF'
			server {
			    listen 127.0.0.1:8080;
			    location / { return 200 "$http_host | $http_x_forwarded_for | $http_x_forwarded_proto"; }
			}
			CONF
			nginx || exit 1
			curl -s -H 'Host: api.rallit.co.kr' -H 'X-Forwarded-For: 198.51.100.1' "http://127.0.0.1$1"
			""";

	@Test
	void courtSearchLocationIsNotWrittenToTheLogs() throws Exception {
		assertThat(nginx(REQUESTS_WHILE_THE_APP_IS_DOWN))
				.contains("\"GET /api/v1/courts/search HTTP/1.1\" 502", "\"GET /api/v1/courts/search/ HTTP/1.1\" 502")
				.contains("connect() failed", "request: \"GET /api/v1/matches HTTP/1.1\"")
				.doesNotContain("latitude", "longitude", "37.558651", "127.004377");
	}

	@ParameterizedTest
	@ValueSource(strings = { "/api/v1/admin/payments", "/api/v1/courts/search" })
	void theAppReceivesTheAddressOfTheClient(String path) throws Exception {
		assertThat(nginx(REQUEST_ECHOED_BY_THE_APP, "sh", path))
				.contains("api.rallit.co.kr | 198.51.100.1, 127.0.0.1 | http");
	}

	private String nginx(String script, String... arguments) throws Exception {
		List<String> command = new ArrayList<>(List.of("docker", "run", "--rm", "--network", "none",
				"--mount", "type=bind,readonly,source=" + repository.resolve("deploy/nginx/api.rallit.co.kr.conf")
						+ ",target=/etc/nginx/conf.d/api.rallit.co.kr.conf",
				"--entrypoint", "sh", NGINX_IMAGE, "-c", script));
		command.addAll(List.of(arguments));
		Result result = run(Map.of(), command.toArray(String[]::new));
		assertThat(result.exitCode()).as(result.output()).isZero();
		return result.output();
	}
}
