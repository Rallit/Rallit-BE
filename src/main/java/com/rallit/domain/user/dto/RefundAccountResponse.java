package com.rallit.domain.user.dto;

import com.rallit.domain.user.entity.RefundAccount;
import com.rallit.domain.user.enums.Bank;
import io.swagger.v3.oas.annotations.media.Schema;

public record RefundAccountResponse(
    @Schema(description = "등록한 환불 계좌. 등록하지 않았거나 삭제했으면 null", types = {"object", "null"})
    RefundAccountDetail account) {

  public static RefundAccountResponse from(RefundAccount account) {
    return new RefundAccountResponse(new RefundAccountDetail(account.getBank(),
        account.getBank().getDisplayName(), account.getAccountNumber(), account.getAccountHolder()));
  }

  public static RefundAccountResponse empty() {
    return new RefundAccountResponse(null);
  }

  public record RefundAccountDetail(
      Bank bank,
      @Schema(description = "화면에 표시할 은행 이름", example = "신한은행") String bankName,
      @Schema(description = "하이픈 없는 계좌번호 전체", example = "110123456789") String accountNumber,
      @Schema(example = "정은수") String accountHolder) {

    @Override
    public String toString() {
      return "RefundAccountDetail[redacted]";
    }
  }
}
