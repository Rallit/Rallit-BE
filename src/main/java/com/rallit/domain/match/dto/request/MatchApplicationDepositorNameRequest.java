package com.rallit.domain.match.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MatchApplicationDepositorNameRequest(
		@Schema(description = "송금할 때 통장에 표시되는 이름", example = "홍길동", maxLength = 20)
		@NotBlank @Size(max = 20) @Pattern(regexp = "\\P{Cntrl}*") String depositorName) {
}
