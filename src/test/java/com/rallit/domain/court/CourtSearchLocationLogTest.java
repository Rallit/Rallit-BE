package com.rallit.domain.court;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.Socket;
import java.nio.charset.StandardCharsets;

import com.rallit.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled", webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class CourtSearchLocationLogTest extends IntegrationTestSupport {

	@LocalServerPort
	private int port;

	@Test
	void malformedSearchesDoNotWriteTheLocationToTheLog(CapturedOutput output) throws Exception {
		String response;
		try (Socket socket = new Socket("127.0.0.1", port)) {
			socket.getOutputStream().write("""
					GET /api/v1/courts/search?latitude=37.558651&longitude=127.004377&keyword=[ HTTP/1.1\r
					Host: api.rallit.co.kr\r
					Connection: close\r
					\r
					""".getBytes(StandardCharsets.US_ASCII));
			response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
		}

		assertThat(response).startsWith("HTTP/1.1 400");
		assertThat(output).doesNotContain("37.558651", "127.004377");
	}
}
