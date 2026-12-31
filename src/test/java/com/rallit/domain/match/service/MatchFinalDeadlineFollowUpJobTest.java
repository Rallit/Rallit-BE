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
class MatchFinalDeadlineFollowUpJobTest {

	private final MatchFinalDeadlineFollowUp followUp = mock();
	private final MatchFinalDeadlineFollowUpJob job = new MatchFinalDeadlineFollowUpJob(followUp);

	@Test
	void processesTheRestWhenOneMatchFails(CapturedOutput output) {
		when(followUp.findDueMatchIds()).thenReturn(List.of(1L, 2L));
		doThrow(new IllegalStateException("처리 실패")).when(followUp).process(1L);

		job.run();

		verify(followUp).process(2L);
		assertThat(output).contains("Final deadline follow-up failed: matchId=1");
	}

	@Test
	void logsWhenTheLookupFails(CapturedOutput output) {
		when(followUp.findDueMatchIds()).thenThrow(new IllegalStateException("조회 실패"));

		job.run();

		assertThat(output).contains("Final deadline follow-up lookup failed");
	}
}
