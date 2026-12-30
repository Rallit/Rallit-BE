package com.rallit.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import com.rallit.support.DeploymentTestSupport;
import org.junit.jupiter.api.Test;

class NginxLogTest extends DeploymentTestSupport {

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

	@Test
	void courtSearchLocationIsNotWrittenToTheLogs() throws Exception {
		Result result = run(Map.of(), "docker", "run", "--rm", "--network", "none",
				"--mount", "type=bind,readonly,source=" + repository.resolve("deploy/nginx/api.rallit.co.kr.conf")
						+ ",target=/etc/nginx/conf.d/api.rallit.co.kr.conf",
				"--entrypoint", "sh", NGINX_IMAGE, "-c", REQUESTS_WHILE_THE_APP_IS_DOWN);

		assertThat(result.exitCode()).as(result.output()).isZero();
		assertThat(result.output())
				.contains("\"GET /api/v1/courts/search HTTP/1.1\" 502", "\"GET /api/v1/courts/search/ HTTP/1.1\" 502")
				.contains("connect() failed", "request: \"GET /api/v1/matches HTTP/1.1\"")
				.doesNotContain("latitude", "longitude", "37.558651", "127.004377");
	}
}
