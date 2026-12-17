package com.rallit.domain.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ProposalSettingRequest(
    @NotNull @Schema(description = "다른 회원의 경기 제안을 받을지 여부") Boolean proposalEnabled) {
}
