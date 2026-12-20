package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.image.dto.ImageUploadRequest;
import com.rallit.domain.image.dto.ImageUploadResponse;
import com.rallit.domain.match.dto.request.ReservationScanRequest;
import com.rallit.domain.match.dto.response.ReservationScanResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "매치 개설")
@SecurityRequirement(name = "bearerAuth")
public interface ReservationScanSwagger {

	@Operation(summary = "예약 내역 캡처 업로드 발급",
			description = """
					예약 내역 캡처(1장, JPG·PNG, 최대 5MiB)를 S3에 올릴 URL과 서명 폼을 반환합니다.

					업로드 URL이 만료되기 전에 S3 업로드와 예약 내역 분석 요청을 마쳐 주세요. 캡처는 분석에만 쓰고 저장하지 않으며,
					예약 증빙으로 쓰이지 않습니다. 자동 입력을 이용할 수 없으면 503을 반환하므로 직접 입력으로 전환해 주세요.
					""")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", useReturnTypeSchema = true)
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
			description = "파일 이름, 형식 또는 크기가 유효하지 않습니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
			description = "온보딩을 완료해야 매치를 개설할 수 있습니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "413",
			description = "이미지 크기가 5MiB를 초과합니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
			description = "자동 입력을 이용할 수 없거나(RESERVATION_SCAN_UNAVAILABLE) 이미지 저장소 장애입니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	ResponseEntity<ApiResponse<ImageUploadResponse>> initiateUpload(
			@Parameter(hidden = true) UserDetails principal,
			@Valid ImageUploadRequest request);

	@Operation(summary = "예약 내역 분석",
			description = """
					업로드한 캡처에서 코트 이름, 코트 번호, 이용 날짜, 이용 시간을 읽어 반환합니다. 수 초가 걸릴 수 있습니다.

					- 읽지 못했거나 확실하지 않은 값은 null입니다. 결제일·신청일·취소 마감일은 이용 날짜로 쓰지 않습니다.
					- 이용 날짜가 매치를 개설할 수 있는 기간(오늘~14일 뒤)이 아니면 null입니다.
					- 이용 시작·종료 시각이 정시가 아니면 그 시각은 null입니다.
					- 자동 입력한 값은 호스트가 확인하고 고친 뒤 매치 개설 API로 보내 주세요.
					- 코트는 `courtCandidates`가 1개일 때만 미리 선택합니다. 여러 개이거나 비어 있으면 `courtName`을 검색어로
					  코트 찾기 화면을 보여 주세요. 선택한 장소는 기존처럼 코트 등록 API로 `courtId`를 받습니다.
					- 업로드 1건은 한 번만 분석합니다. 분석을 시작하면 캡처를 삭제하므로, 다시 분석하려면 새로 업로드해 주세요.
					- 자동 입력할 값이 없으면 200과 `status=FAILED`, 분석 서비스 장애나 시간 초과는 503을 반환합니다.
					  두 경우 모두 직접 입력으로 전환해 주세요.
					- 서버가 혼잡해 이미지를 처리하지 못하면 503(COMMON503)을 반환합니다. 이때는 업로드가 남아 있으니 같은
					  `uploadId`로 다시 요청할 수 있습니다.
					""")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true)
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
			description = "업로드 ID가 없거나(COMMON400) 이미지 형식이 유효하지 않습니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
			description = "온보딩을 완료해야 매치를 개설할 수 있습니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
			description = "본인의 예약 내역 업로드 요청(IMAGE_UPLOAD_NOT_FOUND)을 찾을 수 없습니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
			description = "S3 업로드 전(IMAGE_UPLOAD_NOT_READY)이거나 이미 분석한 업로드(IMAGE_UPLOAD_ALREADY_USED)입니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "410",
			description = "업로드 요청이 만료되었습니다. 캡처를 다시 올려 주세요.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429",
			description = "분석 요청이 많습니다(RESERVATION_SCAN_RATE_LIMITED).",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
			description = "자동 입력을 이용할 수 없거나 분석이 실패·시간 초과되었습니다(RESERVATION_SCAN_UNAVAILABLE). "
					+ "서버가 혼잡하면 COMMON503입니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	ResponseEntity<ApiResponse<ReservationScanResponse>> scan(
			@Parameter(hidden = true) UserDetails principal,
			@Valid ReservationScanRequest request);
}
