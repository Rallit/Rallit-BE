package com.rallit.domain.user.service;

import com.rallit.domain.user.dto.RefundAccountRequest;
import com.rallit.domain.user.dto.RefundAccountResponse;
import com.rallit.domain.user.entity.RefundAccount;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.domain.user.repository.RefundAccountRepository;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RefundAccountService {
  private final UserRepository users;
  private final RefundAccountRepository refundAccounts;

  @Transactional(readOnly = true)
  public RefundAccountResponse get(Long userId) {
    requireActive(users.findById(userId));
    return refundAccounts.findById(userId).map(RefundAccountResponse::from)
        .orElseGet(RefundAccountResponse::empty);
  }

  @Transactional
  public RefundAccountResponse save(Long userId, RefundAccountRequest request) {
    requireActive(users.findByIdForUpdate(userId));
    RefundAccount account = refundAccounts.findById(userId).orElseGet(() -> new RefundAccount(userId));
    account.replace(request.bank(), request.accountNumberDigits(), request.accountHolder().strip());
    return RefundAccountResponse.from(refundAccounts.save(account));
  }

  @Transactional
  public void delete(Long userId) {
    requireActive(users.findByIdForUpdate(userId));
    refundAccounts.findById(userId).ifPresent(refundAccounts::delete);
  }

  private void requireActive(Optional<User> found) {
    User user = found.filter(current -> !current.isWithdrawn())
        .orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
    if (!user.isOnboardingCompleted()) {
      throw new GeneralException(UserErrorStatus.ONBOARDING_REQUIRED);
    }
  }
}
