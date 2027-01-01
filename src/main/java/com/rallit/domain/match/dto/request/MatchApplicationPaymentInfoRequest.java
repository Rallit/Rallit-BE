package com.rallit.domain.match.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MatchApplicationPaymentInfoRequest(
		@Schema(description = "신청자 이름. 입금자명의 처음 값이 됩니다.", example = "홍길동", maxLength = 20)
		@NotBlank @Size(max = 20) @Pattern(regexp = "\\P{Cntrl}*") String name,
		@Schema(description = "휴대폰 번호. 하이픈 없이 숫자만 보냅니다.", example = "01012345678")
		@NotNull @Pattern(regexp = "01[016789][0-9]{7,8}") String phone,
		@Schema(description = "(필수) 개인정보 수집·이용 동의") @NotNull @AssertTrue Boolean privacyAgreed,
		@Schema(description = "(필수) 개인정보 제3자 정보 제공 동의") @NotNull @AssertTrue Boolean thirdPartyAgreed,
		@Schema(description = "(필수) 결제 서비스 이용약관 동의") @NotNull @AssertTrue Boolean paymentTermsAgreed,
		@Schema(description = "(필수) 취소·환불 정책 동의") @NotNull @AssertTrue Boolean refundPolicyAgreed) {
}
