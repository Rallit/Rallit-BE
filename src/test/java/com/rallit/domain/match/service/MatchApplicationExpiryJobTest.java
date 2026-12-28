package com.rallit.domain.match.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class MatchApplicationExpiryJobTest {

	private final MatchApplicationExpiry expiry = mock();
	private final MatchApplicationExpiryJob job = new MatchApplicationExpiryJob(expiry);

	@Test
	void expiresTheRestWhenOneMatchFails(CapturedOutput output) {
		when(expiry.findOverdueMatchIds()).thenReturn(List.of(1L, 2L));
		doThrow(new IllegalStateException("만료 실패")).when(expiry).expire(1L);

		job.run();

		verify(expiry).expire(2L);
		assertThat(output).contains("Application expiry failed: matchId=1");
	}

	@Test
	void logsWhenTheLookupFails(CapturedOutput output) {
		when(expiry.findOverdueMatchIds()).thenThrow(new IllegalStateException("조회 실패"));

		job.run();

		assertThat(output).contains("Application expiry lookup failed");
	}
}
