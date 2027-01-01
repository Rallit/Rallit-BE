package com.rallit.domain.user.entity;

import com.rallit.domain.user.enums.Bank;
import com.rallit.global.entity.BaseEntity;
import com.rallit.global.security.encryption.EncryptedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "user_refund_account")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefundAccount extends BaseEntity {
  public static final int MAX_HOLDER_LENGTH = 50;

  @Id
  private Long userId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private Bank bank;

  @Convert(converter = EncryptedStringConverter.class)
  @Column(nullable = false)
  private String accountNumber;

  @Column(nullable = false, length = MAX_HOLDER_LENGTH)
  private String accountHolder;

  public RefundAccount(Long userId) {
    this.userId = userId;
  }

  public void replace(Bank bank, String accountNumber, String accountHolder) {
    this.bank = bank;
    this.accountNumber = accountNumber;
    this.accountHolder = accountHolder;
  }
}
