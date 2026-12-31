package com.rallit.domain.match.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rallit.domain.match.enums.MatchResultReportReason;
import com.rallit.global.apiPayload.exception.GeneralException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MatchResultReportTest {

	@ParameterizedTest
	@CsvSource({"2, 2", "3, 3", "4, 3", "5, 4", "6, 5"})
	void needsThreeQuartersOfTheParticipants(int participants, int required) {
		assertThat(MatchResultReport.requiredCount(participants)).isEqualTo(required);
	}

	@ParameterizedTest
	@ValueSource(ints = {10, 100})
	void keepsTheDetailWithoutSurroundingSpaces(int length) {
		assertThat(report(MatchResultReportReason.OTHER, " " + "가".repeat(length) + "\n").getDetail())
				.isEqualTo("가".repeat(length));
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 9, 101})
	void rejectsADetailThatIsTooShortOrTooLong(int length) {
		assertRejected(" ".repeat(10) + "가".repeat(length));
	}

	@Test
	void requiresTheDetailOnlyForOther() {
		assertRejected(null);
		assertThat(report(MatchResultReportReason.RESULT_MISMATCH, null).getDetail()).isNull();
		assertThat(report(MatchResultReportReason.DISHONEST_INPUT, "저장하지 않는 신고 내용입니다").getDetail()).isNull();
	}

	private static void assertRejected(String detail) {
		assertThatThrownBy(() -> report(MatchResultReportReason.OTHER, detail))
				.isInstanceOfSatisfying(GeneralException.class,
						failure -> assertThat(failure.getErrorReason().getCode()).isEqualTo("REPORT_DETAIL_REQUIRED"));
	}

	private static MatchResultReport report(MatchResultReportReason reason, String detail) {
		return MatchResultReport.create(null, null, reason, detail);
	}
}
