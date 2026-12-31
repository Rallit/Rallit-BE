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
class MatchResultConfirmationJobTest {

	private final MatchResultConfirmation confirmation = mock();
	private final MatchResultConfirmationJob job = new MatchResultConfirmationJob(confirmation);

	@Test
	void confirmsTheRestWhenOneMatchFails(CapturedOutput output) {
		when(confirmation.findDueMatchIds()).thenReturn(List.of(1L, 2L));
		doThrow(new IllegalStateException("확정 실패")).when(confirmation).confirm(1L);

		job.run();

		verify(confirmation).confirm(2L);
		assertThat(output).contains("Match result confirmation failed: matchId=1");
	}

	@Test
	void logsWhenTheLookupFails(CapturedOutput output) {
		when(confirmation.findDueMatchIds()).thenThrow(new IllegalStateException("조회 실패"));

		job.run();

		assertThat(output).contains("Match result confirmation lookup failed");
	}
}
