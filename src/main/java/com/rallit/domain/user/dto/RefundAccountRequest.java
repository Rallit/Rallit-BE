package com.rallit.domain.user.dto;

import com.rallit.domain.user.entity.RefundAccount;
import com.rallit.domain.user.enums.Bank;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RefundAccountRequest(
    @NotNull Bank bank,
    @NotNull @Pattern(regexp = "[0-9](?:-?[0-9]){9,15}")
        @Schema(description = "숫자 10~16자리. 숫자 사이에 하이픈을 넣어도 되며, 빼고 저장합니다.",
            example = "110123456789") String accountNumber,
    @NotBlank @Size(max = RefundAccount.MAX_HOLDER_LENGTH) @Pattern(regexp = "\\P{Cntrl}*")
        @Schema(description = "예금주. 앞뒤 공백은 빼고 저장합니다.", example = "정은수") String accountHolder) {

  public String accountNumberDigits() {
    return accountNumber.replace("-", "");
  }

  @Override
  public String toString() {
    return "RefundAccountRequest[redacted]";
  }
}
