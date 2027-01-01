package com.rallit.domain.user.dto;

import com.rallit.domain.user.entity.SocialAccount;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.SocialProvider;
import com.rallit.global.config.TimeConfig;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record AccountResponse(
    @Schema(description = "로그인 방법") SocialProvider provider,
    @Schema(description = "소셜 로그인에서 받은 이메일", example = "rallit@example.com") String email,
    @Schema(description = "처음 로그인한 날짜(서울 기준)", example = "2026-11-23") LocalDate joinedOn) {

  public static AccountResponse from(User user, SocialAccount account) {
    return new AccountResponse(account.getProvider(), user.getEmail(),
        LocalDate.ofInstant(user.getCreatedAt(), TimeConfig.SERVICE_ZONE));
  }
}
