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
class MatchCompletionJobTest {

	private final MatchCompletion completion = mock();
	private final MatchCompletionJob job = new MatchCompletionJob(completion);

	@Test
	void completesTheRestWhenOneMatchFails(CapturedOutput output) {
		when(completion.findDueMatchIds()).thenReturn(List.of(1L, 2L));
		doThrow(new IllegalStateException("처리 실패")).when(completion).complete(1L);

		job.run();

		verify(completion).complete(2L);
		assertThat(output).contains("Match completion failed: matchId=1");
	}

	@Test
	void logsWhenTheLookupFails(CapturedOutput output) {
		when(completion.findDueMatchIds()).thenThrow(new IllegalStateException("조회 실패"));

		job.run();

		assertThat(output).contains("Match completion lookup failed");
	}
}
