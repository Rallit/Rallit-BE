package com.rallit.domain.match.dto.response;

import java.util.List;

import com.rallit.domain.court.dto.CourtPlaceResponse;
import com.rallit.domain.match.enums.ReservationScanFailureReason;
import com.rallit.domain.match.enums.ReservationScanStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record ReservationScanResponse(
		@Schema(description = "RECOGNIZED 하나 이상의 값을 읽음, FAILED 자동 입력할 값이 없음") ReservationScanStatus status,
		@Schema(description = "FAILED일 때의 사유. NOT_RESERVATION 예약 내역이 아님, CANCELED 취소·환불된 예약, "
				+ "MULTIPLE_RESERVATIONS 예약이 여러 건, UNRECOGNIZED 읽을 수 없음", types = {"string", "null"})
		ReservationScanFailureReason failureReason,
		@Schema(description = "캡처에 적힌 시설 이름", example = "장충테니스장", types = {"string", "null"}) String courtName,
		@Schema(description = "코트 번호", example = "3", types = {"string", "null"}) String courtNumber,
		@Schema(description = "이용 날짜. 매치를 개설할 수 있는 날짜(오늘~14일 뒤)가 아니면 null", format = "date", example = "2026-12-24", types = {"string", "null"}) String date,
		@Schema(description = "이용 시작 시각(HH:mm). 정시가 아니면 null", example = "14:00", types = {"string", "null"}) String startTime,
		@Schema(description = "이용 종료 시각(HH:mm). 24:00은 다음 날 자정이며 정시가 아니면 null", example = "16:00",
				types = {"string", "null"}) String endTime,
		@Schema(description = "코트 이름으로 찾은 테니스장 후보(최대 5개). 1개일 때만 미리 선택하고, 여러 개이거나 비어 있으면 "
				+ "courtName을 검색어로 코트 찾기 화면을 보여 줍니다.")
		List<CourtPlaceResponse> courtCandidates) {

	public static ReservationScanResponse failed(ReservationScanFailureReason reason) {
		return new ReservationScanResponse(ReservationScanStatus.FAILED, reason, null, null, null, null, null, List.of());
	}
}
